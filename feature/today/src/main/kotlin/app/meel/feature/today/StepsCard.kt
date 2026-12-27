package app.meel.feature.today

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
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.ProgressTrack
import app.meel.core.design.Tag
import app.meel.core.design.Tip
import app.meel.core.design.hourLabels
import app.meel.core.design.is24Hour
import app.meel.core.design.pressable
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import java.time.LocalTime

private const val STEPS_PER_MINUTE = 100
internal const val FILLS_IN = "Fills in as you walk"

/** The hours come only from Google's log, which can lag behind the total or be missing. */
internal const val NO_HOURS_YET = "No hours from Google's step log yet"

/** Today's steps. The top opens the Steps screen; the chart answers to touch by itself. */
@Composable
internal fun StepsCard(home: HomeState, hasSensor: Boolean, onSteps: () -> Unit) = MeelCard {
    val goal = home.profile.stepGoal
    Column(Modifier.pressable(onClick = onSteps)) {
        OpenTitle("Steps today")
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(Format.count(home.steps), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
            Note("of ${Format.count(goal.toLong())}", Modifier.alignByBaseline().weight(1f))
            Tag("${home.steps * 100 / goal}%", Modifier.alignByBaseline(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }
        ProgressTrack(home.steps / goal.toFloat(), Modifier.padding(top = 10.dp))
    }
    if (home.steps > 0) Estimates(home)
    HourChart(home)
    if (home.hours.none { it > 0 }) {
        val why = when {
            home.steps > 0 -> NO_HOURS_YET
            hasSensor -> FILLS_IN
            else -> "This phone has no step counter"
        }
        Note(why, Modifier.padding(top = 8.dp))
    }
}

/** Distance, time and energy are worked out from the step count, so they say "about". */
@Composable
private fun Estimates(home: HomeState) {
    val units = home.profile.units
    val meters = Format.stepMeters(home.steps)
    val type = MaterialTheme.typography.titleLarge
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Metric(Format.distance(meters, units, 1), "About", Modifier.weight(1f), Format.distanceUnit(units), type, Alignment.Start)
        Metric("${home.steps / STEPS_PER_MINUTE}", "On your feet", Modifier.weight(1f), "min", type, Alignment.CenterHorizontally)
        home.profile.weightKg?.let {
            Metric(Format.count(Format.calories(ActivityType.WALK, it, meters)), "Energy", Modifier.weight(1f), "kcal", type, Alignment.End)
        }
    }
}

@Composable
private fun HourChart(home: HomeState) {
    var picked by rememberSaveable(home.today.toEpochDay()) { mutableStateOf<Int?>(null) }
    val is24 = is24Hour()
    val hasHours = home.hours.any { it > 0 }
    BarGraph(
        if (hasHours) home.hours.map { it.toDouble() } else List(24) { 0.0 }, hourLabels(is24), "Steps for each hour of today",
        Modifier.padding(top = 12.dp), selected = picked, onSelect = { it: Int? -> picked = it }.takeIf { hasHours },
        tip = { Tip("${Format.count(home.hours[it])} steps", Format.hourRange(it, is24)) }, marked = LocalTime.now().hour, height = 100.dp,
    )
}
