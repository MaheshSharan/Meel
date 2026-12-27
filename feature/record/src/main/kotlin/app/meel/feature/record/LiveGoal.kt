package app.meel.feature.record

import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.sensors.LiveRun
import app.meel.core.tracking.IntervalPhase
import app.meel.core.tracking.IntervalStage

/** The plan and how much of it is done, in a few words. */
internal fun goalText(live: LiveRun): String {
    val plan = live.plan
    val meters = plan.targetM
    val millis = plan.targetMillis
    return when {
        live.stage != null -> stageText(live.stage!!, plan.intervals?.repeats ?: 0, live.units)
        meters != null -> "${percent(live)} of ${Format.distance(meters, live.units, 1)} ${Format.distanceUnit(live.units)}"
        millis != null -> "${percent(live)} of ${Format.duration(millis)}"
        else -> "${if (live.type == ActivityType.RUN) "Running" else "Walking"} · Open goal"
    }
}

/** How much of the target is done. Null without a distance or time target. */
internal fun progress(live: LiveRun): Float? {
    val meters = live.plan.targetM
    val millis = live.plan.targetMillis
    return when {
        meters != null -> (live.snapshot.distanceM / meters).toFloat()
        millis != null -> live.snapshot.movingMillis.toFloat() / millis
        else -> null
    }
}

private fun percent(live: LiveRun) = "${((progress(live) ?: 0f) * 100).toInt()}%"

internal fun stageText(stage: IntervalStage, repeats: Int, units: Units): String {
    val left = stage.leftMillis?.let { Format.duration(it + 999) } ?: stage.leftM?.let { short(it, units) }.orEmpty()
    return when (stage.phase) {
        IntervalPhase.WARM_UP -> "Warm-up · $left"
        IntervalPhase.WORK -> "Go ${stage.repeat} of $repeats · $left"
        IntervalPhase.REST -> "Easy · $left"
        IntervalPhase.DONE -> "Intervals done"
    }
}

/** Metres below a kilometre, because 0.32 km is hard to read while running. */
internal fun short(meters: Double, units: Units) =
    if (units == Units.METRIC && meters < 1_000) "${meters.toInt()} m" else "${Format.distance(meters, units)} ${Format.distanceUnit(units)}"
