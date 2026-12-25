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
    if (state.hours.any { it > 0 }) Hours(state, measure)
    if (state.usual.isNotEmpty() && state.hours.any { it > 0 }) SoFar(state, measure)
    val meters = Format.stepMeters(steps)
    CardGrid(
        buildList {
            add { MetricCard(R.drawable.ic_path, Format.distance(meters, me.units, 1), "Distance, about", Modifier.weight(1f), Format.distanceUnit(me.units)) }
            add { MetricCard(R.drawable.ic_timer, "${steps / STEPS_PER_MINUTE}", "On your feet, about", Modifier.weight(1f), "min") }
            me.weightKg?.let { weight ->
                add { MetricCard(R.drawable.ic_fire, Format.count(Format.calories(ActivityType.WALK, weight, meters)), "Energy, about", Modifier.weight(1f), "kcal") }
            }
            state.hours.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }?.let { best ->
                add { MetricCard(R.drawable.ic_trend_up, clock(best.index), "Busiest hour", Modifier.weight(1f)) }
            }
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

@Composable
private fun Hours(state: StepsState, measure: StepMeasure) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(state.date.toEpochDay()) { mutableStateOf<Int?>(null) }
    val hour = picked
    CardTitle("Hour by hour")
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
    val total = state.hours.runningFold(0L) { sum, steps -> sum + steps }.drop(1).take(until + 1)
    // The usual total is known at the end of each hour, and this hour is only partly over.
    val before = if (until == 0) 0 else state.usual[until - 1]
    val usual = if (isToday) before + (state.usual[until] - before) * now.minute / 60 else state.usual[until]
    val change = total.last() - usual
    val line = "${measure.text(abs(change), me)} ${measure.unit(me)} ${if (change >= 0) "more" else "less"} than usual${if (isToday) " by now" else ""}"
    CardTitle(if (isToday) "So far today" else "Against your usual day")
    Note(line)
    PaceChart(total, state.usual, line, Modifier.padding(top = 14.dp))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(18.dp)) {
        Text(if (isToday) "Today" else "That day", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
        Text("Usual, last 4 weeks", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

private fun clock(hour: Int): String = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
