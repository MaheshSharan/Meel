package app.meel.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarChart
import app.meel.core.design.CardGrid
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.model.Format
import app.meel.core.model.Slot
import app.meel.core.model.Span
import app.meel.core.tracking.StepTrends
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** A week, month or year. Bars of a year are daily averages, so the goal line fits all three. */
@Composable
internal fun PeriodSteps(state: StepsState, span: Span, back: Int, measure: StepMeasure) {
    val slots = span.slots(state.today, back)
    val from = slots.first().from
    val until = slots.last().until
    val inside = state.days.filterKeys { it in from..until }
    Bars(state, span, back, slots, measure)
    Comparison(state, span, back, measure)
    val walked = inside.count { it.value > 0 }
    val best = inside.maxByOrNull { it.value }?.takeIf { it.value > 0 }
    CardGrid(
        listOf(
            { MetricCard(R.drawable.ic_footprints, measure.text(inside.values.sum(), state.profile), "Total ${measure.unit(state.profile)}", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_target, "${inside.count { it.value >= state.profile.stepGoal }}", "Goals in $walked ${if (walked == 1) "day" else "days"}", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_trophy, best?.let { measure.text(it.value, state.profile) } ?: Format.EMPTY, "Best day", Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_calendar_blank, best?.key?.format(DateTimeFormatter.ofPattern("d MMM")) ?: Format.EMPTY, "Date of the best", Modifier.weight(1f)) },
        ),
    )
}

@Composable
private fun Bars(state: StepsState, span: Span, back: Int, slots: List<Slot>, measure: StepMeasure) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(span, back) { mutableStateOf<Int?>(null) }
    val chosen = picked?.let { slots.getOrNull(it) }
    val value = StepTrends.average(state.days, chosen?.from ?: slots.first().from, chosen?.until ?: slots.last().until)
    val label = when {
        chosen == null -> "Average a day"
        span == Span.YEAR -> "Average a day in ${chosen.from.format(DateTimeFormatter.ofPattern("MMMM"))}"
        else -> Format.day(chosen.from, state.today)
    }
    Metric(measure.text(value, me), label, unit = measure.unit(me), style = MaterialTheme.typography.displaySmall)
    BarChart(
        slots.map { measure.value(StepTrends.average(state.days, it.from, it.until), me) }, slots.map { it.label }, "$label ${measure.text(value, me)} ${measure.unit(me)}",
        Modifier.padding(top = 16.dp), selected = picked, goal = measure.value(me.stepGoal.toLong(), me), height = 170.dp, onSelect = { picked = if (picked == it) null else it },
    )
    Note("The dashed line is your daily goal.", Modifier.padding(top = 10.dp))
}

/** The daily average against the period before. */
@Composable
private fun Comparison(state: StepsState, span: Span, back: Int, measure: StepMeasure) {
    val (now, before) = listOf(back, back + 1).map { at -> span.slots(state.today, at).let { StepTrends.average(state.days, it.first().from, it.last().until) } }
    val isKnown = now > 0 && before > 0
    val me = state.profile
    val colors = MaterialTheme.colorScheme
    val change = now - before
    val word = span.name.lowercase()
    MeelCard {
        CardTitle(if (!isKnown) "Against the $word before" else if (change >= 0) "Moving more" else "Moving less")
        Note(if (!isKnown) "Fills in when both ${word}s have steps" else "${measure.text(abs(change), me)} ${measure.unit(me)} a day ${if (change >= 0) "more" else "less"} than the $word before")
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            val top = maxOf(now, before, 1).toFloat()
            Bar(span.title(state.today, back), if (now > 0) measure.text(now, me) else Format.EMPTY, now / top, colors.secondary, colors.onSecondary)
            Bar(span.title(state.today, back + 1), if (before > 0) measure.text(before, me) else Format.EMPTY, before / top, colors.surfaceContainerHighest, colors.onSurface)
        }
    }
}

@Composable
private fun Bar(label: String, value: String, share: Float, fill: Color, ink: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Row(Modifier.fillMaxWidth().height(34.dp)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceAtLeast(0.3f)).clip(MaterialTheme.shapes.small).background(fill).padding(horizontal = 12.dp), Alignment.CenterStart) {
                Text(value, color = ink, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
