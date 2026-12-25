package app.meel.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarChart
import app.meel.core.design.CardGrid
import app.meel.core.design.GoalRing
import app.meel.core.design.MeelCard
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.PaceChart
import app.meel.core.design.R
import app.meel.core.design.Stepper
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

private const val STEPS_PER_MINUTE = 100
internal const val FILLS_IN = "Fills in as you walk"
/** The hours come only from Google's log, which can lag behind the total or be missing. */
internal const val NO_HOURS_YET = "No hours from Google's step log yet"

@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Labels under 24 bars, one for every six hours. */
internal val HourLabels = List(24) { if (it % 6 == 0) listOf("12a", "6a", "12p", "6p")[it / 6] else "" }

@Composable
internal fun DaySteps(state: StepsState, measure: StepMeasure, onGoal: (Int) -> Unit) {
    val me = state.profile
    val steps = state.days[state.date] ?: 0
    Goal(state, steps, measure, onGoal)
    Hours(state, measure)
    SoFar(state, measure)
    val meters = Format.stepMeters(steps)
    CardGrid(
        buildList {
            add { MetricCard(R.drawable.ic_path, Format.distance(meters, me.units, 1), "Distance, about", Modifier.weight(1f), Format.distanceUnit(me.units)) }
            add { MetricCard(R.drawable.ic_timer, "${steps / STEPS_PER_MINUTE}", "On your feet, about", Modifier.weight(1f), "min") }
            me.weightKg?.let { weight ->
                add { MetricCard(R.drawable.ic_fire, Format.count(Format.calories(ActivityType.WALK, weight, meters)), "Energy, about", Modifier.weight(1f), "kcal") }
            }
            val best = state.hours.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }
            add { MetricCard(R.drawable.ic_trend_up, best?.let { clock(it.index) } ?: Format.EMPTY, "Busiest hour", Modifier.weight(1f)) }
        },
    )
}

@Composable
private fun Goal(state: StepsState, steps: Long, measure: StepMeasure, onGoal: (Int) -> Unit) = MeelCard {
    val me = state.profile
    val left = me.stepGoal - steps
    GoalRing(steps / me.stepGoal.toFloat(), Modifier.padding(vertical = 8.dp).size(212.dp).align(Alignment.CenterHorizontally)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(measure.text(steps, me), style = MaterialTheme.typography.displaySmall)
            Note(measure.unit(me))
            Text("${steps * 100 / me.stepGoal}%", Modifier.padding(top = 4.dp), if (left <= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle("Daily goal")
            Note(if (left <= 0) "Reached" else "${Format.count(left)} to go")
        }
        Stepper(
            Format.count(me.stepGoal.toLong()), "steps", { onGoal(-1) }.takeIf { me.stepGoal > StepGoals.first }, { onGoal(1) }.takeIf { me.stepGoal < StepGoals.last }, isSmall = true,
        )
    }
}

/** Says why the hourly cards are empty. */
private fun StepsState.noHours() = when {
    date != today -> "No hourly record for this day"
    (days[date] ?: 0) > 0 -> NO_HOURS_YET
    else -> FILLS_IN
}

@Composable
private fun Hours(state: StepsState, measure: StepMeasure) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(state.date.toEpochDay()) { mutableStateOf<Int?>(null) }
    val hour = picked
    CardTitle("Hour by hour")
    if (state.hours.none { it > 0 }) {
        Note(state.noHours())
        BarChart(List(24) { 0.0 }, HourLabels, state.noHours(), Modifier.padding(top = 14.dp), hasGrid = true)
        return@MeelCard
    }
    Note(if (hour == null) "Tap a bar for its number" else "${clock(hour)} to ${clock((hour + 1) % 24)}: ${measure.text(state.hours[hour], me)} ${measure.unit(me)}")
    BarChart(
        state.hours.map { measure.value(it, me) }, HourLabels, "${measure.label} for each hour", Modifier.padding(top = 14.dp), selected = hour,
        marked = LocalTime.now().hour.takeIf { state.date == state.today && hour == null }, hasGrid = true, onSelect = { picked = if (picked == it) null else it },
    )
}

/** The running total against the usual day, up to now or for the whole of an earlier day. */
@Composable
private fun SoFar(state: StepsState, measure: StepMeasure) = MeelCard {
    val me = state.profile
    val isToday = state.date == state.today
    val now = LocalTime.now()
    val until = if (isToday) now.hour else 23
    val hasHours = state.hours.any { it > 0 }
    val hasUsual = state.usual.isNotEmpty()
    val total = state.hours.runningFold(0L) { sum, steps -> sum + steps }.drop(1).take(until + 1)
    val line = when {
        !hasHours -> state.noHours()
        !hasUsual -> "Your usual day shows here once you have walked on other days"
        else -> {
            val change = total.last() - state.usualBy(until, if (isToday) now.minute else 60)
            "${measure.text(abs(change), me)} ${measure.unit(me)} ${if (change >= 0) "more" else "less"} than usual${if (isToday) " by now" else ""}"
        }
    }
    CardTitle(if (isToday) "So far today" else "Against your usual day")
    Note(line)
    if (hasHours || hasUsual) PaceChart(if (hasHours) total else emptyList(), state.usual, line, Modifier.padding(top = 14.dp))
    if (hasHours || hasUsual) Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(18.dp)) {
        if (hasHours) Text(if (isToday) "Today" else "That day", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
        if (hasUsual) Text("Usual, last 4 weeks", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

/** The usual total is known at the end of each hour, so within an hour it grows evenly. */
private fun StepsState.usualBy(hour: Int, minute: Int): Long {
    val before = if (hour == 0) 0 else usual[hour - 1]
    return before + (usual[hour] - before) * minute / 60
}

private fun clock(hour: Int): String = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
