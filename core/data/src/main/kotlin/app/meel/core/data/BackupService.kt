package app.meel.core.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

private const val TAG = "BackupService"
private const val CHANNEL = "backup"

/** The recording notification is 1. */
private const val NOTIFICATION_ID = 2

/**
 * Keeps the process and the processor going while [BackupTasks] works, and shows how far it is. It does no work
 * of its own.
 */
@AndroidEntryPoint
class BackupService : Service() {
    @Inject lateinit var tasks: BackupTasks

    private val scope = MainScope()
    private var watching: Job? = null
    private var lastStartId = 0
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meel:backup")
            .apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.backup_channel), NotificationManager.IMPORTANCE_LOW))
        startForeground(NOTIFICATION_ID, notification(tasks.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        wakeLock.acquire(1.hours.inWholeMilliseconds)
        if (watching?.isActive != true) {
            watching = scope.launch {
                tasks.state.takeWhile { it.isRunning }.collect {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(it))
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(lastStartId)
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15 limits how long this kind of service may run in a day. The work goes on without it. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(work: BackupWork): Notification {
        val isSaving = work.step == BackupStep.PACKING || work.step == BackupStep.WRITING
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (isSaving) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_download)
            .setContentTitle(getString(work.step?.label ?: R.string.backup_channel))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) },
            )
        if (work.isRunning) builder.setProgress(100, work.percent ?: 0, work.percent == null)
        return builder.build()
    }

    companion object {
        /** Android can refuse a start from the background. The work then runs unprotected. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, BackupService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Not allowed to start: ${e.javaClass.simpleName}")
            }
        }
    }
}
