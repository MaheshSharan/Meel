package app.meel.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.R
import app.meel.core.design.Stat
import app.meel.core.design.StatGroup
import app.meel.core.design.StatRows
import app.meel.core.model.Format
import app.meel.feature.activities.R as Strings

/** The numbers of an activity, grouped by what they tell. A group without numbers is left out. */
@Composable
internal fun Facts(state: ActivityState) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Summary(state)
    val steps = steps(state)
    val effort = effort(state)
    // A few numbers each share a row. Many of them, or large text, need the width.
    val isShared = steps.isNotEmpty() && effort.size in 1..3 && LocalDensity.current.fontScale <= 1.3f
    val groups: @Composable (Modifier) -> Unit = { modifier ->
        if (steps.isNotEmpty()) StatGroup(R.drawable.ic_footprints, stringResource(Strings.string.fact_steps), steps, modifier, isShared)
        if (effort.isNotEmpty()) StatGroup(R.drawable.ic_fire, stringResource(Strings.string.fact_effort), effort, modifier, isShared)
    }
    if (isShared) {
        Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) { groups(Modifier.weight(1f).fillMaxHeight()) }
    } else {
        groups(Modifier)
    }
}

/** How far and how long, the two things looked at first. */
@Composable
private fun Summary(state: ActivityState) = MeelCard {
    val activity = state.activity
    val units = state.profile.units
    Metric(Format.distance(activity.distanceM, units), stringResource(Strings.string.fact_distance), unit = Format.distanceUnit(units), style = MaterialTheme.typography.displayMedium)
    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
    StatRows(
        buildList {
            add(Stat(Format.duration(activity.movingMillis), stringResource(Strings.string.fact_moving_time)))
            if (activity.distanceM > 0) {
                add(Stat(Format.pace(activity.movingMillis, activity.distanceM, units), stringResource(Strings.string.fact_average_pace), Format.paceUnit(units)))
            }
            add(Stat(Format.duration(activity.endedAtMillis - activity.startedAtMillis), stringResource(Strings.string.fact_total_time)))
        },
    )
}

@Composable
private fun steps(state: ActivityState): List<Stat> = buildList {
    val activity = state.activity
    val steps = activity.steps ?: return@buildList
    add(Stat(Format.count(steps), stringResource(Strings.string.fact_steps)))
    if (steps > 0 && activity.movingMillis > 60_000) add(Stat("${steps * 60_000 / activity.movingMillis}", stringResource(Strings.string.fact_cadence), stringResource(Strings.string.fact_cadence_unit)))
}

@Composable
private fun effort(state: ActivityState): List<Stat> = buildList {
    val activity = state.activity
    val units = state.profile.units
    activity.climbM?.let { add(Stat(Format.climb(it, units), stringResource(Strings.string.fact_climb), Format.climbUnit(units))) }
    val weight = state.profile.weightKg
    if (weight != null && activity.distanceM > 0) {
        add(Stat(Format.count(Format.calories(activity.type, weight, activity.distanceM)), stringResource(Strings.string.fact_energy), stringResource(Strings.string.unit_kcal)))
    }
    activity.averageHeart?.let { add(Stat("$it", stringResource(Strings.string.fact_average_heart), stringResource(Strings.string.unit_bpm))) }
    activity.maxHeart?.let { add(Stat("$it", stringResource(Strings.string.fact_max_heart), stringResource(Strings.string.unit_bpm))) }
}
