package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.localai.LocalLlmManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Sticky foreground service that keeps the loaded local GGUF LLM pinned in RAM
 * across app switches and screen-off states, preventing Android LMK/App Standby
 * from unloading the model until the user explicitly unloads it.
 */
class LocalLlmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "LocalLlmService"
        private const val CHANNEL_ID = "omni_local_llm_channel"
        private const val NOTIFICATION_ID = 2002
        private const val EXTRA_MODEL_NAME = "extra_model_name"
        const val ACTION_UNLOAD = "com.example.service.ACTION_UNLOAD_LOCAL_LLM"

        fun start(context: Context, modelName: String) {
            try {
                val intent = Intent(context, LocalLlmService::class.java).apply {
                    putExtra(EXTRA_MODEL_NAME, modelName)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start LocalLlmService", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, LocalLlmService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop LocalLlmService", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UNLOAD) {
            serviceScope.launch {
                LocalLlmManager.stopGeneration()
                LocalLlmManager.unloadModel(applicationContext)
            }
            // unloadModel stops this service after native release. Stopping here
            // could cancel serviceScope before the queued release even starts.
            return START_NOT_STICKY
        }

        val modelName = intent?.getStringExtra(EXTRA_MODEL_NAME)
            ?: LocalLlmManager.getLoadedModel()?.name
            ?: "Локальный ИИ"

        val notification = buildNotification(modelName)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground failed", e)
        }

        return START_NOT_STICKY
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Intentionally ignore UI_HIDDEN / BACKGROUND trims so the model stays warm in RAM.
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            if (!LocalLlmManager.isGenerating.value) {
                serviceScope.launch { LocalLlmManager.unloadModel(applicationContext) }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Локальный ИИ в памяти",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Удерживает загруженную локальную GGUF-модель в ОЗУ без повторной загрузки"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(modelName: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val unloadIntent = Intent(this, LocalLlmService::class.java).apply {
            action = ACTION_UNLOAD
        }
        val unloadPending = PendingIntent.getService(
            this,
            11,
            unloadIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Локальный ИИ активен в памяти")
            .setContentText("$modelName • готова к мгновенным ответам")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Выгрузить из RAM", unloadPending)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
