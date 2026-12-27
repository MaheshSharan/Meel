package app.meel.feature.activities

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.R
import app.meel.core.design.card
import app.meel.core.design.contours
import app.meel.core.model.Format

/** The three numbers that matter most, large. */
@Composable
internal fun Headline(state: ActivityState) {
    val activity = state.activity
    val units = state.profile.units
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().card().contours().padding(18.dp)) {
        Metric(Format.distance(activity.distanceM, units), "Distance", unit = Format.distanceUnit(units), style = type.displayMedium)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Metric(Format.duration(activity.movingMillis), "Moving time", Modifier.weight(1f))
            Metric(Format.pace(activity.movingMillis, activity.distanceM, units), "Average pace", Modifier.weight(1f), Format.paceUnit(units))
        }
    }
}

private class Fact(@DrawableRes val icon: Int, val label: String, val value: String)

private fun facts(state: ActivityState): List<Fact> = buildList {
    val activity = state.activity
    val units = state.profile.units
    add(Fact(R.drawable.ic_timer, "Total time", Format.duration(activity.endedAtMillis - activity.startedAtMillis)))
    val steps = activity.steps
    if (steps != null) add(Fact(R.drawable.ic_footprints, "Steps", Format.count(steps)))
    if (steps != null && steps > 0 && activity.movingMillis > 60_000) {
        add(Fact(R.drawable.ic_lightning, "Cadence", "${steps * 60_000 / activity.movingMillis} /min"))
    }
    if (activity.climbM != null) add(Fact(R.drawable.ic_trend_up, "Climb, estimate", "${Format.climb(activity.climbM, units)} ${Format.climbUnit(units)}"))
    val weight = state.profile.weightKg
    if (weight != null && activity.distanceM > 0) {
        add(Fact(R.drawable.ic_fire, "Energy, estimate", "${Format.count(Format.calories(activity.type, weight, activity.distanceM))} kcal"))
    }
    activity.averageHeart?.let { add(Fact(R.drawable.ic_heart, "Average heart rate", "$it bpm")) }
    activity.maxHeart?.let { add(Fact(R.drawable.ic_heartbeat, "Highest heart rate", "$it bpm")) }
}

/** Everything else, one line each. */
@Composable
internal fun Details(state: ActivityState) = MeelCard {
    CardTitle("Details")
    facts(state).forEachIndexed { i, fact ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(fact.icon), null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(fact.label, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(fact.value, style = MaterialTheme.typography.titleMedium)
        }
    }
}
