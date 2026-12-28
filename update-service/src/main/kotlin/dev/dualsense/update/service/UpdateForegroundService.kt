package dev.dualsense.update.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.dualsense.update.domain.model.UpdateState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Mantém o processo e a CPU ativos durante a gravação, mesmo com a tela apagada. */
class UpdateForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val coordinator get() = (application as UpdateServiceHost).updateCoordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job?.isActive == true) return START_NOT_STICKY
        createChannel()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(coordinator.state.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (_: SecurityException) {
            // O tipo connectedDevice exige acesso USB já concedido: o controle saiu antes do início.
            coordinator.failToStart()
            stopSelf()
            return START_NOT_STICKY
        }

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:update")
            .apply { acquire(WAKE_LOCK_LIMIT_MS) }
        job = scope.launch {
            val notifications = launch {
                coordinator.state.collect(::showProgress)
            }
            try {
                coordinator.run()
            } finally {
                notifications.cancel()
                stopSelf()
            }
        }
        // Uma gravação interrompida não pode recomeçar sozinha.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun showProgress(state: UpdateState) {
        if (state.isActive) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(state))
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.update_channel_name), NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun notification(state: UpdateState): Notification {
        val reconnecting = state is UpdateState.Reconnecting
        val percent = (state as? UpdateState.Running)?.percent ?: 0
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_update_notification)
            .setContentTitle(getString(R.string.update_notification_title))
            .setContentText(
                getString(
                    if (reconnecting) R.string.update_notification_reconnecting else R.string.update_notification_text,
                ),
            )
            .setProgress(100, percent, reconnecting)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "update"
        const val NOTIFICATION_ID = 1
        const val WAKE_LOCK_LIMIT_MS = 30 * 60 * 1000L
    }
}
