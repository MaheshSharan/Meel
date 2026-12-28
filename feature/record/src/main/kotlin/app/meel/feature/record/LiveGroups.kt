package app.meel.feature.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.R
import app.meel.core.design.Stat
import app.meel.core.design.StatGroup
import app.meel.core.model.Format
import app.meel.core.model.HeartZone
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import app.meel.feature.record.R as RecordR

/** The live numbers, grouped as on the finished activity: pace, steps, effort. */
@Composable
internal fun LiveGroups(live: LiveRun, me: Profile, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val now = live.snapshot
    val unit = Format.paceUnit(live.units)
    StatGroup(
        R.drawable.ic_gauge, stringResource(RecordR.string.record_pace),
        listOf(
            Stat(Format.pace(1_000, now.speedMps, live.units, 0.3), stringResource(RecordR.string.record_now), unit),
            Stat(Format.pace(now.movingMillis, now.distanceM, live.units), stringResource(RecordR.string.record_average), unit),
        ),
    ) { CurrentSplit(live) }
    StatGroup(R.drawable.ic_footprints, stringResource(RecordR.string.record_steps), steps(live))
    StatGroup(R.drawable.ic_fire, stringResource(RecordR.string.record_effort), effort(live, me))
}

@Composable
private fun steps(live: LiveRun): List<Stat> {
    val minutes = live.snapshot.movingMillis / 60_000.0
    val cadence = live.steps?.takeIf { minutes > 0.3 }?.let { Format.count((it / minutes).toLong()) }
    return listOf(
        Stat(live.steps?.let(Format::count) ?: Format.EMPTY, stringResource(RecordR.string.record_steps)),
        Stat(cadence ?: Format.EMPTY, stringResource(RecordR.string.record_cadence), stringResource(RecordR.string.record_per_minute)),
    )
}

@Composable
private fun effort(live: LiveRun, me: Profile): List<Stat> = buildList {
    val now = live.snapshot
    add(Stat(Format.climb(now.climbM, live.units), stringResource(RecordR.string.record_climb_estimate), Format.climbUnit(live.units)))
    me.weightKg?.let { add(Stat(Format.count(Format.calories(live.type, it, now.distanceM)), stringResource(RecordR.string.record_energy_estimate), stringResource(RecordR.string.record_unit_kcal))) }
    if (me.heartSensor != null) add(Stat(live.heart?.toString() ?: Format.EMPTY, heartLabel(live.heart, me.maxHeartRate), stringResource(RecordR.string.record_unit_bpm)))
}

/** Names the zone the pulse is in, once a maximum heart rate is set. */
@Composable
internal fun heartLabel(bpm: Int?, maxHeartRate: Int?): String =
    bpm?.let { HeartZone.of(it, maxHeartRate) }?.let { stringResource(RecordR.string.record_zone, it.number.toString()) } ?: stringResource(RecordR.string.record_heart_rate)

/** The kilometre or mile being covered right now. */
@Composable
private fun CurrentSplit(live: LiveRun) {
    val now = live.snapshot
    val splitM = live.units.splitM
    val done = (now.distanceM / splitM).toInt()
    val begin = remember(done, live.units) { now.points.lastOrNull { it.distanceM <= done * splitM } }
    val meters = now.distanceM - done * splitM
    val millis = now.movingMillis - (begin?.movingMillis ?: 0)
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (splitM == 1_000.0) RecordR.string.record_kilometre else RecordR.string.record_mile, (done + 1).toString()), Modifier.weight(1f), colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        Text("${Format.duration(millis)} · ${Format.pace(millis, meters, live.units, 40.0)} ${Format.paceUnit(live.units)}", style = MaterialTheme.typography.titleSmall)
    }
}
