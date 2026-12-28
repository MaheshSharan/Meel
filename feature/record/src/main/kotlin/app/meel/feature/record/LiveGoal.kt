package app.meel.feature.record

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.sensors.LiveRun
import app.meel.core.tracking.IntervalPhase
import app.meel.core.tracking.IntervalStage

/** The plan and how much of it is done, in a few words. */
@Composable
internal fun goalText(live: LiveRun): String {
    val plan = live.plan
    val meters = plan.targetM
    val millis = plan.targetMillis
    return when {
        live.stage != null -> stageText(live.stage!!, plan.intervals?.repeats ?: 0, live.units)
        meters != null -> stringResource(R.string.record_percent_of_distance, percent(live), Format.distance(meters, live.units, 1), Format.distanceUnit(live.units))
        millis != null -> stringResource(R.string.record_percent_of_time, percent(live), Format.duration(millis))
        else -> stringResource(if (live.type == ActivityType.RUN) R.string.record_running_open else R.string.record_walking_open)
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

@Composable
internal fun stageText(stage: IntervalStage, repeats: Int, units: Units): String {
    val left = stage.leftMillis?.let { Format.duration(it + 999) } ?: stage.leftM?.let { short(it, units) }.orEmpty()
    return when (stage.phase) {
        IntervalPhase.WARM_UP -> stringResource(R.string.record_stage_warm_up, left)
        IntervalPhase.WORK -> stringResource(R.string.record_stage_work, stage.repeat.toString(), repeats.toString(), left)
        IntervalPhase.REST -> stringResource(R.string.record_stage_rest, left)
        IntervalPhase.DONE -> stringResource(R.string.record_stage_done)
    }
}

/** Metres below a kilometre, because 0.32 km is hard to read while running. */
internal fun short(meters: Double, units: Units) =
    if (units == Units.METRIC && meters < 1_000) "${meters.toInt()} m" else "${Format.distance(meters, units)} ${Format.distanceUnit(units)}"
