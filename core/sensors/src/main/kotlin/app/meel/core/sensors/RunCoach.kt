package app.meel.core.sensors

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import app.meel.core.model.Format
import app.meel.core.model.Plan
import app.meel.core.model.Units
import app.meel.core.tracking.Analysis
import app.meel.core.tracking.IntervalPhase
import app.meel.core.tracking.IntervalStage
import app.meel.core.tracking.RouteState
import app.meel.core.tracking.RunSnapshot
import kotlin.math.roundToInt

/** The signal is only worth a warning while the run is counting. */
internal val LiveRun.isMissingGps get() = isGpsLost && !isPaused && !isSaving

/** Tells once when the signal goes and once when it is back. A pause changes nothing until it is over. */
internal class GpsWatch {
    private var isMissing = false

    fun cue(live: LiveRun): String? {
        if (live.isPaused || live.isSaving || live.isMissingGps == isMissing) return null
        isMissing = live.isMissingGps
        return if (isMissing) "GPS signal lost" else "GPS signal is back"
    }
}

/** Notices what is worth telling during a recording. It always vibrates, and speaks when the voice is on. */
internal class RunCoach(context: Context, private val voice: Voice) {
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var splits = 0
    private var isAutoPaused = false
    private var isDistanceReached = false
    private var isTimeReached = false
    private var stage: Pair<IntervalPhase, Int>? = null
    private var routeState: RouteState? = null
    private var gps = GpsWatch()

    /** Remembers what was already told before the app was closed. */
    fun begin(now: RunSnapshot, units: Units, plan: Plan) {
        splits = (now.distanceM / units.splitM).toInt()
        isAutoPaused = now.isAutoPaused && now.distanceM > 0
        isDistanceReached = plan.targetM?.let { now.distanceM >= it } == true
        isTimeReached = plan.targetMillis?.let { now.movingMillis >= it } == true
        stage = null
        routeState = null
        gps = GpsWatch()
    }

    /** True when another whole kilometre or mile was finished. */
    fun follow(live: LiveRun, hasVoice: Boolean): Boolean {
        val now = live.snapshot
        val finished = (now.distanceM / live.units.splitM).toInt()
        val isNewSplit = finished > splits
        val cues = mutableListOf<String>()
        if (isNewSplit) {
            splits = finished
            cues += splitCue(now, live.units)
        }
        // A pause by hand is announced where it happens, and ends any automatic one.
        // Waiting at the start line is not a pause, so it gets no "Resumed" either.
        val isStillNow = !live.isPaused && now.isAutoPaused && now.distanceM > 0
        if (isStillNow != isAutoPaused && !live.isPaused) cues += if (isStillNow) "Auto paused" else "Resumed"
        isAutoPaused = isStillNow
        gps.cue(live)?.let { cues += it }
        live.plan.targetM?.let {
            if (!isDistanceReached && now.distanceM >= it) cues += "Target reached. Well done!".also { isDistanceReached = true }
        }
        live.plan.targetMillis?.let {
            if (!isTimeReached && now.movingMillis >= it) cues += "Target time reached. Well done!".also { isTimeReached = true }
        }
        live.stage?.let { current ->
            val key = current.phase to current.repeat
            if (key != stage) cues += stageCue(current, live.plan, live.units)
            stage = key
        }
        live.routeState?.let { current ->
            if (current == RouteState.OFF && routeState == RouteState.ON) cues += "You are off the route"
            if (current == RouteState.ON && routeState == RouteState.OFF) cues += "Back on the route"
            routeState = current
        }
        if (cues.isNotEmpty()) buzz()
        if (hasVoice) cues.forEach(voice::say)
        return isNewSplit
    }

    /** Says what the vibration is for, as Android may drop one without a purpose while the app is not on the screen. */
    fun buzz() {
        val effect = VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION))
        } else {
            @Suppress("DEPRECATION") // the only way to name the purpose before Android 13
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        }
    }

    private fun splitCue(now: RunSnapshot, units: Units): String {
        val last = Analysis.splits(now.points, units.splitM).getOrNull(splits - 1)
        val unit = if (units == Units.METRIC) "kilometre" else "mile"
        val lap = last?.let { " Last $unit, ${Format.spokenDuration(it.movingMillis)}." }.orEmpty()
        return "$splits $unit${if (splits == 1) "" else "s"}. Time, ${Format.spokenDuration(now.movingMillis)}.$lap"
    }

    private fun stageCue(stage: IntervalStage, plan: Plan, units: Units): String {
        val length = stage.leftMillis?.let { Format.spokenDuration((it / 1_000.0).roundToInt() * 1_000L) } ?: stage.leftM?.let { Format.spokenDistance(it, units) }.orEmpty()
        return when (stage.phase) {
            IntervalPhase.WARM_UP -> "Warm up, $length"
            IntervalPhase.WORK -> "Go. ${stage.repeat} of ${plan.intervals?.repeats}, $length"
            IntervalPhase.REST -> "Easy, $length"
            IntervalPhase.DONE -> "Intervals finished. Well done!"
        }
    }
}
