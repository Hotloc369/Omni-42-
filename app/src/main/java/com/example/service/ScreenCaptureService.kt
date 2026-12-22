package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference

/**
 * Live Screen Sharing Foreground Service (MediaProjection + VirtualDisplay + ImageReader).
 * Holds the most recent downscaled screen frame in memory so Cloud Vision models can directly
 * see what is on the user's screen during active screen sharing.
 */
class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    @Volatile
    private var lastCapturedElapsedMs = 0L

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "omni_screen_share_channel"
        private const val NOTIFICATION_ID = 2003
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        const val ACTION_STOP = "com.example.service.ACTION_STOP_SCREEN_SHARE"

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _lastFrameTimeMs = MutableStateFlow(0L)
        val lastFrameTimeMs: StateFlow<Long> = _lastFrameTimeMs.asStateFlow()

        private val latestFrameBitmap = AtomicReference<Bitmap?>(null)

        fun start(context: Context, resultCode: Int, data: Intent) {
            try {
                val intent = Intent(context, ScreenCaptureService::class.java).apply {
                    putExtra(EXTRA_RESULT_CODE, resultCode)
                    putExtra(EXTRA_RESULT_DATA, data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ScreenCaptureService", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ScreenCaptureService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop ScreenCaptureService", e)
            }
        }

        fun captureLatestBase64(maxWidth: Int = 768, quality: Int = 75): String? {
            if (!_isSharing.value) return null
            val bmp = latestFrameBitmap.get() ?: return null
            if (bmp.isRecycled) return null
            return try {
                val scaled = if (bmp.width > maxWidth) {
                    val ratio = maxWidth.toFloat() / bmp.width.toFloat()
                    val targetH = (bmp.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bmp, maxWidth, targetH, true)
                } else {
                    bmp
                }
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (scaled !== bmp) {
                    scaled.recycle()
                }
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } catch (e: Exception) {
                Log.w(TAG, "captureLatestBase64 failed", e)
                null
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "startForeground mediaProjection failed", e)
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startProjection(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        cleanupProjection()
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            val projection = mgr?.getMediaProjection(resultCode, data)
            if (projection == null) {
                stopSelf()
                return
            }
            mediaProjection = projection

            val thread = HandlerThread("OmniScreenCapture").apply { start() }
            handlerThread = thread
            val handler = Handler(thread.looper)
            backgroundHandler = handler

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    cleanupProjection()
                    stopSelf()
                }
            }, handler)

            val metrics = DisplayMetrics()
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)

            val rawW = metrics.widthPixels.coerceAtLeast(360)
            val rawH = metrics.heightPixels.coerceAtLeast(640)
            val scale = if (rawW > 720) 720f / rawW.toFloat() else 1f
            val capW = (rawW * scale).toInt().coerceAtLeast(360)
            val capH = (rawH * scale).toInt().coerceAtLeast(480)
            val densityDpi = metrics.densityDpi.coerceAtLeast(160)

            val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            lastCapturedElapsedMs = 0L
            reader.setOnImageAvailableListener({ r ->
                val img = try {
                    r.acquireLatestImage()
                } catch (_: Exception) {
                    null
                } ?: return@setOnImageAvailableListener

                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastCapturedElapsedMs != 0L && nowElapsed - lastCapturedElapsedMs < 1000L) {
                    try {
                        img.close()
                    } catch (_: Exception) {}
                    return@setOnImageAvailableListener
                }
                lastCapturedElapsedMs = nowElapsed

                try {
                    val planes = img.planes
                    if (planes.isNotEmpty()) {
                        val buffer = planes[0].buffer
                        val pixelStride = planes[0].pixelStride
                        val rowStride = planes[0].rowStride
                        val rowPadding = (rowStride - pixelStride * capW).coerceAtLeast(0)
                        val allocWidth = capW + if (pixelStride > 0) rowPadding / pixelStride else 0
                        val fullBitmap = Bitmap.createBitmap(
                            allocWidth.coerceAtLeast(capW),
                            capH,
                            Bitmap.Config.ARGB_8888
                        )
                        fullBitmap.copyPixelsFromBuffer(buffer)
                        val cropped = if (fullBitmap.width != capW) {
                            Bitmap.createBitmap(fullBitmap, 0, 0, capW, capH).also {
                                fullBitmap.recycle()
                            }
                        } else {
                            fullBitmap
                        }
                        val prev = latestFrameBitmap.getAndSet(cropped)
                        if (prev != null && !prev.isRecycled && prev !== cropped) {
                            prev.recycle()
                        }
                        _lastFrameTimeMs.value = System.currentTimeMillis()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture error", e)
                } finally {
                    try {
                        img.close()
                    } catch (_: Exception) {}
                }
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "OmniScreenVision",
                capW,
                capH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            _isSharing.value = true
        } catch (e: Exception) {
            Log.e(TAG, "startProjection failed", e)
            cleanupProjection()
            stopSelf()
        }
    }

    private fun cleanupProjection() {
        _isSharing.value = false
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {}
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {}
        imageReader = null

        try {
            mediaProjection?.stop()
        } catch (_: Exception) {}
        mediaProjection = null

        try {
            handlerThread?.quitSafely()
        } catch (_: Exception) {}
        handlerThread = null
        backgroundHandler = null

        latestFrameBitmap.getAndSet(null)?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Трансляция экрана для ИИ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Позволяет Omni видеть экран во время активной трансляции"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            21,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            22,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Трансляция экрана активна")
            .setContentText("Omni видит экран и готов помогать по нему")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Остановить", stopPending)
            .build()
    }

    override fun onDestroy() {
        cleanupProjection()
        super.onDestroy()
    }
}
