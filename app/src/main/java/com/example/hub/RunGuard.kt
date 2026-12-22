package com.example.hub

import android.app.*
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.device.ActionDeclined

object RunGuard {
    private var active: Job? = null
    val progress = MutableStateFlow("")
    fun stop() { active?.cancel() }

    suspend fun <T> run(context: Context, block: suspend () -> T): T {
        if (active != null) throw ActionDeclined("Дождитесь завершения другой команды.")
        active = currentCoroutineContext()[Job]
        try { return block() } finally {
            active = null
            progress.value = ""
            runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(4711) }
        }
    }

    suspend fun step(context: Context, index: Int, count: Int) {
        currentCoroutineContext().ensureActive()
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false)
            throw ActionDeclined("Экран заблокирован.")
        val label = "Omni · действие $index из $count"
        progress.value = label
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return@runCatching
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
                NotificationChannel("actions", "Выполнение команд", NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getBroadcast(context, 4711, Intent(context, StopReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(4711, NotificationCompat.Builder(context, "actions")
                .setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle(label)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET).setOnlyAlertOnce(true)
                .setOngoing(true).addAction(android.R.drawable.ic_delete, "Остановить", stop).build())
        }
    }
}
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { RunGuard.stop() }
}
