package app.meel.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.R
import app.meel.core.design.Stat
import app.meel.core.design.StatGroup
import app.meel.core.design.StatRows
import app.meel.core.model.Format

/** The numbers of an activity, grouped by what they tell. A group without numbers is left out. */
@Composable
internal fun Facts(state: ActivityState) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Summary(state)
    val steps = steps(state)
    if (steps.isNotEmpty()) StatGroup(R.drawable.ic_footprints, "Steps", steps)
    val effort = effort(state)
    if (effort.isNotEmpty()) StatGroup(R.drawable.ic_fire, "Effort", effort)
}

/** How far and how long, the two things looked at first. */
@Composable
private fun Summary(state: ActivityState) = MeelCard {
    val activity = state.activity
    val units = state.profile.units
    Metric(Format.distance(activity.distanceM, units), "Distance", unit = Format.distanceUnit(units), style = MaterialTheme.typography.displayMedium)
    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
    StatRows(
        buildList {
            add(Stat(Format.duration(activity.movingMillis), "Moving time"))
            if (activity.distanceM > 0) {
                add(Stat(Format.pace(activity.movingMillis, activity.distanceM, units), "Average pace", Format.paceUnit(units)))
            }
            add(Stat(Format.duration(activity.endedAtMillis - activity.startedAtMillis), "Total time"))
        },
    )
}

private fun steps(state: ActivityState): List<Stat> = buildList {
    val activity = state.activity
    val steps = activity.steps ?: return@buildList
    add(Stat(Format.count(steps), "Steps"))
    if (steps > 0 && activity.movingMillis > 60_000) add(Stat("${steps * 60_000 / activity.movingMillis}", "Cadence", "/min"))
}

private fun effort(state: ActivityState): List<Stat> = buildList {
    val activity = state.activity
    val units = state.profile.units
    activity.climbM?.let { add(Stat(Format.climb(it, units), "Climb, estimate", Format.climbUnit(units))) }
    val weight = state.profile.weightKg
    if (weight != null && activity.distanceM > 0) {
        add(Stat(Format.count(Format.calories(activity.type, weight, activity.distanceM)), "Energy, estimate", "kcal"))
    }
    activity.averageHeart?.let { add(Stat("$it", "Average heart rate", "bpm")) }
    activity.maxHeart?.let { add(Stat("$it", "Highest heart rate", "bpm")) }
}
