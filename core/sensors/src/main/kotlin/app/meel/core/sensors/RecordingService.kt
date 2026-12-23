package app.meel.core.sensors

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.meel.core.data.RunJournal
import app.meel.core.model.Fix
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

data class Recording(val sessionId: Long, val startedAtMillis: Long, val fixCount: Int = 0, val last: Fix? = null)

/** Records a run in the foreground. Android may kill it at any time, so the journal is the truth. */
@AndroidEntryPoint
class RecordingService : LifecycleService() {
    @Inject lateinit var journal: RunJournal
    @Inject lateinit var location: LocationSource
    @Inject lateinit var stepSensor: StepSensor
    @Inject lateinit var sampler: StepSampler

    private var recording: Job? = null
    private var stepCounter: Long? = null
    private val pending = mutableListOf<Fix>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when {
            // After a kill, Finish can arrive before the restart, so the service may not be in the foreground yet.
            intent?.action == ACTION_STOP -> if (recording != null || enterForeground()) stop()
            recording == null && enterForeground() -> recording = lifecycleScope.launch { record(isRestart = intent == null) }
        }
        return START_STICKY
    }

    private suspend fun record(isRestart: Boolean) = coroutineScope {
        val unfinished = journal.unfinished()
        if (isRestart && unfinished == null) {
            stopSelf()
            return@coroutineScope
        }
        val now = System.currentTimeMillis()
        val sessionId = unfinished ?: journal.start(now)
        FieldLog.add(this@RecordingService, "recording session=$sessionId restart=$isRestart resumed=${unfinished != null}")
        mutableState.value = Recording(sessionId, now)
        stepSensor.read()?.let { sampler.record(it) }

        launch { stepSensor.counter.collect { stepCounter = it } }
        launch {
            while (true) {
                delay(5.seconds)
                flush(sessionId)
            }
        }
        location.positions.collect { position ->
            val fix = position.toFix(stepCounter)
            pending += fix
            mutableState.value = state.value?.let { it.copy(fixCount = it.fixCount + 1, last = fix) }
        }
    }

    private suspend fun flush(sessionId: Long) {
        if (pending.isEmpty()) return
        val batch = pending.toList()
        journal.append(sessionId, batch)
        pending.subList(0, batch.size).clear()
    }

    private fun stop() {
        lifecycleScope.launch {
            withContext(NonCancellable) {
                recording?.cancelAndJoin()
                val sessionId = journal.unfinished()
                if (sessionId != null) {
                    flush(sessionId)
                    stepCounter?.let { sampler.record(it) }
                    journal.finish(sessionId, System.currentTimeMillis())
                    FieldLog.add(this@RecordingService, "recording session=$sessionId finished")
                }
                mutableState.value = null
                ServiceCompat.stopForeground(this@RecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** False when Android refuses, which can happen on a restart from the background. The user is then asked to resume. */
    private fun enterForeground(): Boolean = try {
        val canCountSteps = checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        val health = if (canCountSteps && android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, ongoing(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or health)
        true
    } catch (e: RuntimeException) { // SecurityException or ForegroundServiceStartNotAllowedException
        FieldLog.add(this, "foreground refused: ${e.javaClass.simpleName}")
        askToResume()
        stopSelf()
        false
    }

    private fun ongoing(): Notification = notification()
        .setContentTitle(getString(R.string.recording_title))
        .setOngoing(true)
        .setUsesChronometer(true)
        .setWhen(System.currentTimeMillis())
        .setRequestPromotedOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_WORKOUT)
        .addAction(0, getString(R.string.recording_stop), command(ACTION_STOP))
        .build()

    private fun askToResume() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val prompt = notification()
            .setContentTitle(getString(R.string.recording_interrupted))
            .setContentText(getString(R.string.recording_resume))
            .setContentIntent(command(ACTION_START))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, prompt)
    }

    private fun notification(): NotificationCompat.Builder {
        val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(getString(R.string.recording_channel))
            .setSound(null, null)
            .setVibrationEnabled(false)
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stone)
    }

    private fun command(action: String): PendingIntent = PendingIntent.getForegroundService(
        this,
        0,
        Intent(this, RecordingService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val ACTION_START = "app.meel.START"
        private const val ACTION_STOP = "app.meel.STOP"
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1

        private val mutableState = MutableStateFlow<Recording?>(null)

        /** The run in progress, or null. */
        val state: StateFlow<Recording?> = mutableState.asStateFlow()

        /** Call from a visible screen: Android allows location services to start only from there. */
        fun start(context: Context) = send(context, ACTION_START)

        fun stop(context: Context) = send(context, ACTION_STOP)

        private fun send(context: Context, action: String) =
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java).setAction(action))
    }
}

private fun Location.toFix(stepCounter: Long?) = Fix(
    atMillis = time,
    elapsedNanos = elapsedRealtimeNanos,
    latitude = latitude,
    longitude = longitude,
    accuracyM = accuracy,
    altitudeM = altitude.takeIf { hasAltitude() },
    altitudeAccuracyM = verticalAccuracyMeters.takeIf { hasVerticalAccuracy() },
    mslAltitudeM = if (android.os.Build.VERSION.SDK_INT >= 34 && hasMslAltitude()) mslAltitudeMeters else null,
    speedMps = speed.takeIf { hasSpeed() },
    speedAccuracyMps = speedAccuracyMetersPerSecond.takeIf { hasSpeedAccuracy() },
    bearingDeg = bearing.takeIf { hasBearing() },
    stepCounter = stepCounter,
)
