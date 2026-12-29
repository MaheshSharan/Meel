package app.meel.feature.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.ProgressTrack
import app.meel.core.design.Tip
import app.meel.core.design.hourLabels
import app.meel.core.design.is24Hour
import app.meel.core.design.pressable
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import java.time.LocalTime

private const val STEPS_PER_MINUTE = 100
@StringRes
internal val FILLS_IN = R.string.today_fills_in

/** The hours come only from Google's log, which can lag behind the total or be missing. A build without it has none. */
@StringRes
internal fun noHoursYet(hasStepLog: Boolean) = if (hasStepLog) R.string.today_no_hours_yet else R.string.today_no_hourly_log

/** Today's steps. The top opens the Steps screen; the chart answers to touch by itself. */
@Composable
internal fun StepsCard(home: HomeState, hasSensor: Boolean, onSteps: () -> Unit) = MeelCard {
    val goal = home.profile.stepGoal
    Column(Modifier.pressable(onClick = onSteps)) {
        OpenTitle(stringResource(R.string.today_steps_today))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(Format.count(home.steps), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
            Note(stringResource(R.string.today_of_goal_percent, Format.count(goal.toLong()), (home.steps * 100 / goal).toString()), Modifier.alignByBaseline())
        }
        ProgressTrack(home.steps / goal.toFloat(), Modifier.padding(top = 10.dp))
    }
    if (home.steps > 0) Estimates(home)
    HourChart(home)
    if (home.hours.none { it > 0 }) {
        val why = when {
            home.steps > 0 -> noHoursYet(home.hasStepLog)
            hasSensor -> FILLS_IN
            else -> R.string.today_no_step_counter
        }
        Note(stringResource(why), Modifier.padding(top = 8.dp))
    }
}

/** Distance, time and energy are worked out from the step count, so they say "about". */
@Composable
private fun Estimates(home: HomeState) {
    val units = home.profile.units
    val meters = Format.stepMeters(home.steps)
    val type = MaterialTheme.typography.titleLarge
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Metric(Format.distance(meters, units, 1), stringResource(R.string.today_distance), Modifier.weight(1f), Format.distanceUnit(units), type, Alignment.Start)
        Metric("${home.steps / STEPS_PER_MINUTE}", stringResource(R.string.today_on_feet), Modifier.weight(1f), stringResource(R.string.today_minutes_unit), type, Alignment.CenterHorizontally)
        home.profile.weightKg?.let {
            Metric(Format.count(Format.calories(ActivityType.WALK, it, meters)), stringResource(R.string.today_energy), Modifier.weight(1f), stringResource(R.string.today_unit_kcal), type, Alignment.End)
        }
    }
}

@Composable
private fun HourChart(home: HomeState) {
    var picked by rememberSaveable(home.today.toEpochDay()) { mutableStateOf<Int?>(null) }
    val is24 = is24Hour()
    val hasHours = home.hours.any { it > 0 }
    val resources = LocalResources.current
    BarGraph(
        if (hasHours) home.hours.map { it.toDouble() } else List(24) { 0.0 }, hourLabels(is24), stringResource(R.string.today_steps_each_hour),
        Modifier.padding(top = 4.dp), selected = picked, onSelect = { it: Int? -> picked = it }.takeIf { hasHours },
        tip = { Tip(resources.getQuantityString(R.plurals.today_steps_count, home.hours[it].toInt(), Format.count(home.hours[it])), Format.hourRange(it, is24)) }, marked = LocalTime.now().hour, height = 100.dp,
    )
}
