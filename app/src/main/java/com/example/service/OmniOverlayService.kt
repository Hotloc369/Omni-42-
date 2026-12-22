package com.example.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.ui.overlay.AssistantOverlayActivity

/**
 * Lightweight animated Omni orbit mark for the floating assistant shortcut.
 */
class FloatingLivingSphereView(context: Context) : View(context) {

    private var breathPhase = 0f

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1800
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            breathPhase = it.animatedValue as Float
            invalidate()
        }
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stopPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        animator.start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isRunning) {
            animator.start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val baseRadius = (w.coerceAtMost(h) / 2f) - 6f
        val density = resources.displayMetrics.density

        if (com.example.hub.RunGuard.progress.value.isNotBlank()) {
            stopPaint.color = Color.rgb(197, 47, 61)
            canvas.drawCircle(cx, cy, baseRadius, stopPaint)
            stopPaint.color = Color.WHITE
            val r = baseRadius * .38f
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, 4 * density, 4 * density, stopPaint)
            return
        }

        // Soft outer aura.
        val auraAlpha = (30 + (70 * breathPhase)).toInt().coerceIn(0, 255)
        val auraRadius = baseRadius * (1.05f + 0.12f * breathPhase)
        auraPaint.shader = RadialGradient(
            cx, cy, auraRadius,
            intArrayOf(
                Color.argb(auraAlpha, 0, 240, 255),
                Color.argb((auraAlpha * 0.5f).toInt(), 139, 92, 246),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.5f, 0.85f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, auraPaint)

        // Dark base keeps the thin orbit mark legible on bright screens.
        corePaint.shader = RadialGradient(
            cx * 0.9f, cy * 0.8f, baseRadius,
            intArrayOf(
                Color.parseColor("#1C1C26"),
                Color.parseColor("#0A0A0C"),
                Color.parseColor("#000000")
            ),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, baseRadius - 2f * density, corePaint)

        // Fine outline and two orbital paths form a compact Omni "O" mark.
        ringPaint.strokeWidth = 1.4f * density
        ringPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(
                Color.parseColor("#87F3FF"),
                Color.parseColor("#7B83FF"),
                Color.parseColor("#C4A4FF"),
                Color.parseColor("#87F3FF")
            ),
            null
        )
        canvas.drawCircle(cx, cy, baseRadius - 2f * density, ringPaint)

        orbitPaint.strokeWidth = 1.8f * density
        orbitPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.parseColor("#00D9FF"), Color.parseColor("#8B6CFF"), Color.parseColor("#00D9FF")),
            null
        )
        val orbitRadius = baseRadius * 0.72f
        canvas.save()
        canvas.rotate(-34f + (breathPhase - 0.5f) * 8f, cx, cy)
        canvas.drawOval(cx - orbitRadius, cy - orbitRadius * 0.42f,
            cx + orbitRadius, cy + orbitRadius * 0.42f, orbitPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(44f, cx, cy)
        orbitPaint.alpha = 150
        canvas.drawOval(cx - orbitRadius * 0.68f, cy - orbitRadius * 0.3f,
            cx + orbitRadius * 0.68f, cy + orbitRadius * 0.3f, orbitPaint)
        orbitPaint.alpha = 255
        canvas.restore()

        nodePaint.color = Color.WHITE
        canvas.drawCircle(cx, cy, baseRadius * 0.13f, nodePaint)
        nodePaint.color = Color.parseColor("#67E8F9")
        canvas.drawCircle(cx + orbitRadius * 0.55f, cy - orbitRadius * 0.42f,
            baseRadius * 0.075f, nodePaint)
        nodePaint.color = Color.parseColor("#B69CFF")
        canvas.drawCircle(cx - orbitRadius * 0.48f, cy + orbitRadius * 0.30f,
            baseRadius * 0.06f, nodePaint)
    }
}

class OmniOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null

    companion object {
        private const val TAG = "OmniOverlayService"
        private const val NOTIFICATION_CHANNEL_ID = "omni_overlay_channel"
        private const val NOTIFICATION_ID = 2001

        fun start(context: Context) {
            try {
                val intent = Intent(context, OmniOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        context.startForegroundService(intent)
                    } catch (e: Exception) {
                        Log.w(TAG, "startForegroundService failed, falling back to startService", e)
                        context.startService(intent)
                    }
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error starting overlay service", e)
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, OmniOverlayService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping overlay service", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY keeps the floating assistant shortcut available across apps.
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        try {
            createNotificationChannel()
            val notification = buildForegroundNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
                }
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground caught exception, continuing overlay view setup", e)
        }

        try {
            setupFloatingBubble()
        } catch (e: Exception) {
            Log.e(TAG, "setupFloatingBubble failed", e)
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Omni Ассистент",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Фоновый режим работы плавающего ассистента Omni"
                    setShowBadge(false)
                }
                val manager = getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "createNotificationChannel failed", e)
            }
        }
    }

    private fun buildForegroundNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Omni Ассистент активен")
            .setContentText("Плавающая кнопка Omni готова к командам")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun setupFloatingBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted, stopping service")
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
        if (windowManager == null) {
            Log.e(TAG, "WindowManager is null")
            stopSelf()
            return
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Fixed compact size: 58dp x 58dp.
        val density = resources.displayMetrics.density
        val sizePx = (58 * density).toInt()

        val prefs = com.example.hub.Hub(this).prefs
        val maxX = (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0)
        val maxY = (resources.displayMetrics.heightPixels - sizePx - (55 * density).toInt()).coerceAtLeast(0)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (prefs.getBoolean("right", true)) maxX else 0
            y = (prefs.getFloat("height", 0.52f) * maxY).toInt()
        }

        // Create the custom animated Omni orbit mark.
        val sphereView = FloatingLivingSphereView(this)
        sphereView.contentDescription = "Панель Omni. Во время выполнения — остановить."

        // Dragging & Click Handling
        sphereView.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isClick = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isClick = true
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            isClick = false
                        }
                        params.x = (initialX + dx).coerceIn(0, maxX)
                        params.y = (initialY + dy).coerceIn(0, maxY)
                        try {
                            windowManager?.updateViewLayout(sphereView, params)
                        } catch (_: Exception) {}
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isClick) {
                            params.x = if (params.x > maxX / 2) maxX else 0
                            prefs.edit().putBoolean("right", params.x > 0)
                                .putFloat("height", params.y.toFloat() / maxY.coerceAtLeast(1)).apply()
                            runCatching { windowManager?.updateViewLayout(sphereView, params) }
                        } else if (com.example.hub.RunGuard.progress.value.isNotBlank()) {
                            com.example.hub.RunGuard.stop()
                        } else {
                            // Launch Assistant Overlay expanded bottom panel
                            try {
                                val overlayIntent = Intent(this@OmniOverlayService, AssistantOverlayActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    putExtra("START_EXPANDED", true)
                                }
                                startActivity(overlayIntent)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error launching AssistantOverlayActivity", e)
                            }
                        }
                        return true
                    }
                }
                return false
            }
        })

        floatingView = sphereView
        try {
            windowManager?.addView(floatingView, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add floating view to WindowManager", e)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (floatingView != null) {
            try {
                windowManager?.removeView(floatingView)
            } catch (e: Exception) {
                Log.w(TAG, "Error removing floating view", e)
            }
            floatingView = null
        }
    }
}
