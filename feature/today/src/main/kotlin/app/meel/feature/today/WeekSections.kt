package app.meel.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.meel.core.design.ActivityRow
import app.meel.core.design.BarGraph
import app.meel.core.design.CardGrid
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.Stepper
import app.meel.core.design.Tip
import app.meel.core.model.Format
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.format.TextStyle
import kotlin.math.abs

@Composable
internal fun WeekGoal(state: WeekState, days: List<WeekDay>, back: Int, onGoal: (Int) -> Unit) = MeelCard {
    val units = state.profile.units
    val unit = Format.distanceUnit(units)
    val total = days.sumOf { it.distanceM }
    val goal = state.profile.weeklyGoalM
    Metric(Format.distance(total, units, 1), "of ${Format.distance(goal, units, 0)} $unit", unit = unit, style = MaterialTheme.typography.displaySmall)
    ProgressTrack((total / goal).toFloat(), Modifier.padding(vertical = 12.dp))
    val left = ChronoUnit.DAYS.between(state.today, days.last().date) + 1
    Note(
        when {
            back > 0 -> if (total >= goal) "Reached" else "Short by ${Format.distance(goal - total, units, 1)} $unit"
            total >= goal -> "Goal reached"
            else -> "${goalLeft(total, goal, units)}, $left ${if (left == 1L) "day" else "days"} left"
        },
    )
    Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        CardTitle("Weekly goal", Modifier.weight(1f).padding(top = 12.dp))
        Stepper("${state.goal} $unit", "weekly goal", { onGoal(-1) }.takeIf { state.canLower }, { onGoal(1) }.takeIf { state.canRaise }, isSmall = true)
    }
}

@Composable
internal fun WeekChart(state: WeekState, days: List<WeekDay>, back: Int) = MeelCard {
    var picked by rememberSaveable(back) { mutableStateOf<Int?>(null) }
    val units = state.profile.units
    val locale = LocalConfiguration.current.locales[0]
    CardTitle("Distance by day, ${Format.distanceUnit(units)}")
    BarGraph(
        days.map { it.distanceM / units.splitM }, weekdayLabels(locale, TextStyle.SHORT), "Distance for each day of the week",
        Modifier.padding(top = 10.dp), period = days.firstOrNull()?.date, selected = picked, onSelect = { picked = it },
        tip = { Tip("${Format.distance(days[it].distanceM, units)} ${Format.distanceUnit(units)}", days[it].date.format(DateTimeFormatter.ofPattern("EEE d MMM"))) },
        marked = days.indexOfFirst { it.date == state.today }.takeIf { it >= 0 },
    )
}

@Composable
internal fun WeekNumbers(state: WeekState, days: List<WeekDay>, back: Int) {
    val units = state.profile.units
    val activities = days.flatMap { it.activities }
    val change = days.sumOf { it.distanceM } - state.days(back + 1).sumOf { it.distanceM }
    val signed = "${if (change < 0) "−" else "+"}${Format.distance(abs(change), units, 1)}"
    CardGrid(
        listOf(
            { MetricCard(R.drawable.ic_path, "${activities.size}", "Activities", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_timer, Format.hoursMinutes(activities.sumOf { it.movingMillis }), "Moving time", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_footprints, Format.count(days.sumOf { it.steps }), "Steps", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_trend_up, signed, "Vs week before", Modifier.weight(1f), Format.distanceUnit(units)) },
        ),
    )
}

/** Every day with what was recorded on it. Days still to come are faded. */
@Composable
internal fun DayByDay(state: WeekState, days: List<WeekDay>, onOpen: (Long) -> Unit) = MeelCard {
    val units = state.profile.units
    CardTitle("Day by day")
    days.forEachIndexed { i, day ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().alpha(if (day.date > state.today) 0.45f else 1f).padding(vertical = 12.dp), Arrangement.SpaceBetween) {
            Text(day.date.format(DateTimeFormatter.ofPattern("EEEE d")), style = MaterialTheme.typography.titleSmall)
            Note("${Format.distance(day.distanceM, units, 1)} ${Format.distanceUnit(units)} · ${Format.count(day.steps)} steps")
        }
        day.activities.forEach { ActivityRow(it, units, { onOpen(it.id) }) }
    }
}
