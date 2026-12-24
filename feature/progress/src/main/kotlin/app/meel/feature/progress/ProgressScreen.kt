package app.meel.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.design.BarChart
import app.meel.core.design.Choice
import app.meel.core.design.ListRow
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.SectionTitle
import app.meel.core.model.Activity
import app.meel.core.model.BestEffort
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.model.Units
import app.meel.core.model.weekStart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

enum class Span { WEEK, MONTH, YEAR }

enum class Measure { DISTANCE, TIME, STEPS }

data class ProgressState(
    val profile: Profile,
    val today: LocalDate,
    val activities: List<Activity>,
    val steps: Map<LocalDate, Long>,
    val bests: List<BestEffort>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(account: Account, steps: StepRepository, activities: ActivityRepository) : ViewModel() {
    val state = today().flatMapLatest { today ->
        combine(
            account.profile.filterNotNull(), activities.activities, steps.days(today.minusYears(5), today), activities.bests,
        ) { profile, all, days, bests -> ProgressState(profile, today, all, days, bests) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** One bar: the days it covers and its label. */
private class Slot(val from: LocalDate, val until: LocalDate, val label: String)

private fun slots(span: Span, today: LocalDate, back: Int): List<Slot> {
    val locale = Locale.getDefault()
    return when (span) {
        Span.WEEK -> List(7) {
            val day = today.weekStart().minusWeeks(back.toLong()).plusDays(it.toLong())
            Slot(day, day, day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale))
        }
        Span.MONTH -> {
            val first = today.withDayOfMonth(1).minusMonths(back.toLong())
            List(first.lengthOfMonth()) {
                val day = first.plusDays(it.toLong())
                Slot(day, day, if (it % 7 == 0) "${it + 1}" else "")
            }
        }
        Span.YEAR -> List(12) {
            val month = LocalDate.of(today.year - back, it + 1, 1)
            Slot(month, month.plusMonths(1).minusDays(1), month.month.getDisplayName(TextStyle.NARROW, locale))
        }
    }
}

private fun title(span: Span, slots: List<Slot>, back: Int): String = when (span) {
    Span.WEEK -> if (back == 0) "This week" else {
        val day = DateTimeFormatter.ofPattern("d MMM")
        "${slots.first().from.format(day)} to ${slots.last().until.format(day)}"
    }
    Span.MONTH -> slots.first().from.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    Span.YEAR -> "${slots.first().from.year}"
}

@Composable
fun ProgressScreen(onOpen: (Long) -> Unit, model: ProgressViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val data = state ?: return
    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    var measure by rememberSaveable { mutableStateOf(Measure.DISTANCE) }
    var back by rememberSaveable { mutableStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val slots = slots(span, data.today, back)
    val units = data.profile.units

    Page("Progress") {
        Choice(listOf(Span.WEEK to "Week", Span.MONTH to "Month", Span.YEAR to "Year"), span, { span = it; back = 0; picked = null })
        Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(R.drawable.ic_arrow_left, "Earlier", { back++; picked = null })
            Text(title(span, slots, back), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            if (back > 0) RoundIcon(R.drawable.ic_caret_right, "Later", { back--; picked = null }) else Spacer(Modifier.padding(24.dp))
        }
        val values = slots.map { slot -> value(data, measure, slot.from, slot.until) }
        // The list can also shrink under a picked bar when the date rolls into a shorter month.
        val selected = picked?.takeIf { it in slots.indices }
        val shown = selected?.let { slots[it] } ?: Slot(slots.first().from, slots.last().until, "")
        val total = value(data, measure, shown.from, shown.until)
        Metric(
            show(total, measure, units), selected?.let { pickedLabel(slots[it], span) } ?: "Total",
            unit = when (measure) { Measure.DISTANCE -> Format.distanceUnit(units); Measure.STEPS -> "steps"; Measure.TIME -> null },
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(20.dp))
        BarChart(
            values, slots.map { it.label }, "${title(span, slots, back)}, total ${show(total, measure, units)}", selected = selected,
            goal = data.profile.stepGoal.toDouble().takeIf { measure == Measure.STEPS && span != Span.YEAR }, onSelect = { picked = if (picked == it) null else it },
        )
        Choice(
            listOf(Measure.DISTANCE to "Distance", Measure.TIME to "Time", Measure.STEPS to "Steps"), measure, { measure = it }, Modifier.padding(top = 20.dp),
        )
        Totals(data, slots.first().from, slots.last().until)
        Bests(data, onOpen)
    }
}

private fun value(data: ProgressState, measure: Measure, from: LocalDate, until: LocalDate): Double = when (measure) {
    Measure.DISTANCE -> data.activities.filter { it.date in from..until }.sumOf { it.distanceM }
    Measure.TIME -> data.activities.filter { it.date in from..until }.sumOf { it.movingMillis }.toDouble()
    Measure.STEPS -> data.steps.filterKeys { it in from..until }.values.sum().toDouble()
}

private fun show(value: Double, measure: Measure, units: Units) = when (measure) {
    Measure.DISTANCE -> Format.distance(value, units, 1)
    Measure.TIME -> Format.duration(value.toLong())
    Measure.STEPS -> Format.count(value.toLong())
}

private fun pickedLabel(slot: Slot, span: Span) =
    if (span == Span.YEAR) slot.from.format(DateTimeFormatter.ofPattern("MMMM")) else slot.from.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))

@Composable
private fun Totals(data: ProgressState, from: LocalDate, until: LocalDate) {
    val inside = data.activities.filter { it.date in from..until }
    val units = data.profile.units
    val loads = inside.mapNotNull { it.load }
    val weeks = ((ChronoUnit.DAYS.between(from, minOf(until, data.today)) + 1) / 7.0).coerceAtLeast(1.0)
    SectionTitle("In this period")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Metric("${inside.size}", "Activities", Modifier.weight(1f))
        Metric(Format.duration(inside.sumOf { it.movingMillis }), "Moving time", Modifier.weight(1f))
        Metric(Format.climb(inside.sumOf { it.climbM ?: 0.0 }, units), "Climb", Modifier.weight(1f), Format.climbUnit(units))
    }
    if (loads.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
            Metric(Format.count(loads.sum().toLong()), "Training load", Modifier.weight(1f))
            Metric(Format.count((loads.sum() / weeks).toLong()), "Load per week", Modifier.weight(2f))
        }
        Note("Load is how hard it felt times minutes. A steady rise is safer than a jump.", Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Bests(data: ProgressState, onOpen: (Long) -> Unit) {
    SectionTitle("Personal bests")
    if (data.bests.isEmpty()) {
        PandaBanner("No bests yet", "Your fastest 1 km, 5 km and more show up here after a run.", PandaPose.STAND)
        return
    }
    data.bests.forEachIndexed { i, best ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val date = data.activities.find { it.id == best.activityId }?.date
        ListRow(Format.raceName(best.distanceM), subtitle = date?.let { Format.day(it) }, icon = R.drawable.ic_trophy, onClick = { onOpen(best.activityId) }) {
            Text(Format.duration(best.movingMillis), style = MaterialTheme.typography.titleLarge)
        }
    }
}
