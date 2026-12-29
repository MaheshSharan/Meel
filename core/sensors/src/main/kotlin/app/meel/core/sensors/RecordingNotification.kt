package app.meel.core.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.Metric
import androidx.core.app.NotificationManagerCompat
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.tracking.RunSnapshot
import java.time.Duration

private const val CHANNEL = "recording"

internal enum class NotificationAction(val command: ServiceCommand, @StringRes val label: Int) {
    PAUSE(ServiceCommand.PAUSE, R.string.recording_pause),
    RESUME(ServiceCommand.RESUME, R.string.recording_resume),
    LAP(ServiceCommand.LAP, R.string.recording_lap),
    FINISH(ServiceCommand.FINISH, R.string.recording_finish),
}

/** Finishing takes a pause first, so a stray tap cannot end a run. While it is read back or saved there is nothing to press. */
internal fun actionsFor(live: LiveRun?): List<NotificationAction> = when {
    live == null || live.isSaving -> emptyList()
    live.isPaused -> listOf(NotificationAction.RESUME, NotificationAction.FINISH)
    else -> listOf(NotificationAction.PAUSE, NotificationAction.LAP)
}

/** The card on the lock screen and in the shade. Android 17 shows its three numbers large, older versions as text. */
internal class RecordingNotification(private val context: Context, private val command: (ServiceCommand) -> PendingIntent) {
    private val manager = NotificationManagerCompat.from(context)

    fun ongoing(live: LiveRun?): Notification {
        val units = live?.units ?: Units.METRIC
        val now = live?.snapshot ?: RunSnapshot()
        val distance = "${Format.distance(now.distanceM, units)} ${Format.distanceUnit(units)}"
        val pace = "${Format.pace(now.movingMillis, now.distanceM, units)} ${Format.paceUnit(units)}"
        val isPaused = live?.isPaused == true
        val state = when {
            isPaused -> R.string.recording_paused
            live?.isMissingGps == true -> R.string.recording_gps_lost
            else -> null
        }
        val builder = builder()
            .setContentTitle(state?.let { "${context.getString(it)} · $distance" } ?: distance)
            .setContentText("${Format.duration(now.movingMillis)} · $pace")
            .setShortCriticalText(distance)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setRequestPromotedOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(openApp())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (Build.VERSION.SDK_INT >= 37 && live != null) builder.setStyle(metrics(live))
        progress(live)?.let { builder.setProgress(1_000, (it * 1_000).toInt().coerceIn(0, 1_000), false) }
        actionsFor(live).forEach { builder.addAction(0, context.getString(it.label), command(it.command)) }
        return builder.build()
    }

    fun show(live: LiveRun?) = post(ongoing(live))

    fun askToResume(canLocate: Boolean) = post(
        builder()
            .setContentTitle(context.getString(R.string.recording_interrupted))
            .setContentText(context.getString(R.string.recording_tap_to_resume))
            // Without the permission a resume from here would be refused again. The app asks for it first.
            .setContentIntent(if (canLocate) command(ServiceCommand.RESUME) else openApp())
            .setAutoCancel(true)
            .build(),
    )

    /** Android can refuse a start that comes just after the app was left. Without this the person would run unrecorded. */
    fun tellNotStarted() = post(
        builder().setContentTitle(context.getString(R.string.recording_not_started)).setContentText(context.getString(R.string.recording_try_again))
            .setContentIntent(openApp()).setAutoCancel(true).build(),
    )

    fun cancel() = manager.cancel(ID)

    /** Android runs the stopwatch itself, so it stays exact between our updates. */
    @RequiresApi(37)
    private fun metrics(live: LiveRun): NotificationCompat.MetricStyle {
        val now = live.snapshot
        val chronometer = Metric.TimeDifference.FORMAT_CHRONOMETER
        val time = if (live.isTicking) Metric.TimeDifference.forStopwatch(live.snapshotAt - now.movingMillis, chronometer)
        else Metric.TimeDifference.forPausedStopwatch(Duration.ofMillis(now.movingMillis), chronometer)
        val distance = Metric.FixedText(Format.distance(now.distanceM, live.units), Format.distanceUnit(live.units))
        val third = live.heart?.let { Metric(Metric.FixedInt(it, "bpm"), context.getString(R.string.recording_heart)) }
            ?: Metric(Metric.FixedText(Format.pace(now.movingMillis, now.distanceM, live.units), Format.paceUnit(live.units)), context.getString(R.string.recording_pace))
        return NotificationCompat.MetricStyle()
            .addMetric(Metric(distance, context.getString(R.string.recording_distance)))
            .addMetric(Metric(time, context.getString(R.string.recording_time)))
            .addMetric(third)
            .setCriticalMetric(0)
    }

    private fun progress(live: LiveRun?): Double? {
        val plan = live?.plan ?: return null
        val meters = plan.targetM
        val millis = plan.targetMillis
        return when {
            meters != null -> live.snapshot.distanceM / meters
            millis != null -> live.snapshot.movingMillis.toDouble() / millis
            else -> null
        }
    }

    @SuppressLint("MissingPermission") // checked on the first line
    private fun post(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        manager.notify(ID, notification)
    }

    private fun builder(): NotificationCompat.Builder {
        val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.recording_channel))
            .setSound(null, null)
            .setVibrationEnabled(false)
            .build()
        manager.createNotificationChannel(channel)
        return NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_panda)
    }

    private fun openApp() = PendingIntent.getActivity(
        context, 0,
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.putExtra(RecordingService.EXTRA_OPEN, RecordingService.OPEN_LIVE),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ID = 1
    }
}
