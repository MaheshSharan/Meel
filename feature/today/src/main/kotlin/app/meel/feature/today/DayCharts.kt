package app.meel.feature.today

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.Legend
import app.meel.core.design.Line
import app.meel.core.design.LineGraph
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Scale
import app.meel.core.design.Tip
import app.meel.core.design.hourLabels
import app.meel.core.design.is24Hour
import app.meel.core.design.niceTop
import app.meel.core.model.Format
import java.time.LocalTime
import kotlin.math.abs

/** Says why the hourly cards are empty. */
@StringRes
private fun StepsState.noHours() = when {
    date != today -> R.string.today_no_hourly_record
    (days[date] ?: 0) > 0 -> noHoursYet(hasStepLog)
    // Hours only come from the step log, so without one they never fill in.
    else -> if (hasStepLog) FILLS_IN else R.string.today_no_hourly_log
}

@Composable
internal fun HourCard(state: StepsState, measure: StepMeasure) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(state.date.toEpochDay()) { mutableStateOf<Int?>(null) }
    val is24 = is24Hour()
    val hasHours = state.hours.any { it > 0 }
    CardTitle(stringResource(R.string.today_hour_by_hour))
    if (!hasHours) Note(stringResource(state.noHours()))
    val resources = LocalResources.current
    BarGraph(
        if (hasHours) state.hours.map { measure.value(it, me) / measure.perUnit(me) } else List(24) { 0.0 }, hourLabels(is24),
        stringResource(R.string.today_measure_each_hour, stringResource(measure.label)), Modifier.padding(top = 10.dp),
        period = state.date, selected = picked, onSelect = { it: Int? -> picked = it }.takeIf { hasHours },
        tip = { Tip(measure.amount(state.hours[it], me, resources), Format.hourRange(it, is24)) },
        marked = LocalTime.now().hour.takeIf { state.date == state.today },
    )
}

/** The running total against the usual day, up to now or for the whole of an earlier day. */
@Composable
internal fun SoFarCard(state: StepsState, measure: StepMeasure) = MeelCard {
    val isToday = state.date == state.today
    CardTitle(stringResource(if (isToday) R.string.today_so_far else R.string.today_against_usual))
    val until = if (isToday) LocalTime.now().hour else 23
    val hasUsual = state.usual.isNotEmpty()
    // One hour alone would draw a stray line that says nothing.
    if (!hasUsual && state.hours.take(until + 1).count { it > 0 } < 2) {
        Note(stringResource(if (state.hours.any { it > 0 }) R.string.today_line_after_another_hour else state.noHours()))
        return@MeelCard
    }
    Note(summary(state, measure, until, LocalResources.current))
    SoFarChart(state, measure, until)
}

private fun summary(state: StepsState, measure: StepMeasure, until: Int, resources: Resources): String {
    val me = state.profile
    if (state.hours.none { it > 0 }) return resources.getString(state.noHours())
    if (state.usual.isEmpty()) return resources.getString(R.string.today_usual_shows_later)
    val isToday = state.date == state.today
    val change = state.hours.take(until + 1).sum() - state.usualBy(until, if (isToday) LocalTime.now().minute else 60)
    val sentence = when {
        change >= 0 -> if (isToday) R.string.today_more_than_usual_by_now else R.string.today_more_than_usual
        else -> if (isToday) R.string.today_less_than_usual_by_now else R.string.today_less_than_usual
    }
    return resources.getString(sentence, measure.amount(abs(change), me, resources))
}

@Composable
private fun SoFarChart(state: StepsState, measure: StepMeasure, until: Int) {
    val me = state.profile
    var picked by rememberSaveable(state.date.toEpochDay()) { mutableStateOf<Int?>(null) }
    val is24 = is24Hour()
    val name = stringResource(if (state.date == state.today) R.string.today_today else R.string.today_that_day)
    val resources = LocalResources.current
    val total = if (state.hours.none { it > 0 }) emptyList() else state.hours.runningFold(0L) { sum, steps -> sum + steps }.drop(1).take(until + 1)
    val scaled = { steps: Long -> (measure.value(steps, me) / measure.perUnit(me)).toFloat() }
    val lines = listOf(
        Line(stringResource(R.string.today_usual_last_weeks), state.usual.map(scaled), MaterialTheme.colorScheme.outline, isDashed = true),
        Line(name, total.map(scaled), MaterialTheme.colorScheme.secondary),
    ).filter { it.values.isNotEmpty() }
    val top = niceTop(lines.maxOf { it.values.max() }.coerceAtLeast(1f).toDouble()).toFloat()
    LineGraph(
        lines, 24, Scale(0f, top), stringResource(R.string.today_running_total, stringResource(measure.label).lowercase()), Modifier.padding(top = 10.dp),
        labels = hourLabels(is24), period = state.date, selected = picked, onSelect = { picked = it },
        tip = { hour ->
            val own = resources.getString(R.string.today_name_value, name, total.getOrNull(hour)?.let { measure.text(it, me) } ?: Format.EMPTY)
            val by = Format.hour((hour + 1) % 24, is24)
            val usual = state.usual.getOrNull(hour)?.let { resources.getString(R.string.today_usual_by, measure.text(it, me), by) }
            Tip(own, usual ?: resources.getString(R.string.today_by, by))
        },
    )
    Legend(lines.asReversed(), Modifier.padding(top = 10.dp))
}

/** The usual total is known at the end of each hour, so within an hour it grows evenly. */
private fun StepsState.usualBy(hour: Int, minute: Int): Long {
    val before = if (hour == 0) 0 else usual[hour - 1]
    return before + (usual[hour] - before) * minute / 60
}
