package app.meel.feature.today

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.ButtonKind
import app.meel.core.design.CardGrid
import app.meel.core.design.GoalLine
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.Tip
import app.meel.core.model.Format
import app.meel.core.model.Slot
import app.meel.core.model.Span
import app.meel.core.tracking.StepTrends
import app.meel.feature.today.R as TodayR
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** A week, month or year. Bars of a year are daily averages, so the goal line fits all three. */
@Composable
internal fun PeriodSteps(state: StepsState, span: Span, back: Int, measure: StepMeasure, onOpenDay: (LocalDate) -> Unit) {
    val slots = span.slots(state.today, back)
    val from = slots.first().from
    val until = slots.last().until
    val inside = state.days.filterKeys { it in from..until }
    Bars(state, span, back, slots, measure, onOpenDay)
    Comparison(state, span, back, measure)
    val walked = inside.count { it.value > 0 }
    val best = inside.maxByOrNull { it.value }?.takeIf { it.value > 0 }
    val bestDay = best?.let { stringResource(TodayR.string.today_best_day_on, it.key.format(DateTimeFormatter.ofPattern("d MMM"))) } ?: stringResource(TodayR.string.today_best_day)
    val unit = measure.unit(state.profile, LocalResources.current)
    CardGrid(
        listOf(
            { MetricCard(R.drawable.ic_footprints, measure.text(inside.values.sum(), state.profile), stringResource(TodayR.string.today_total_unit, unit), Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_target, stringResource(TodayR.string.today_count_of, inside.count { it.value >= state.profile.stepGoal }.toString(), walked.toString()), stringResource(TodayR.string.today_goal_days), Modifier.weight(1f)) },
            { MetricCard(R.drawable.ic_trophy, best?.let { measure.text(it.value, state.profile) } ?: Format.EMPTY, bestDay, Modifier.weight(1f)) },
        ),
    )
}

@Composable
private fun Bars(state: StepsState, span: Span, back: Int, slots: List<Slot>, measure: StepMeasure, onOpenDay: (LocalDate) -> Unit) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(span, back) { mutableStateOf<Int?>(null) }
    // The month can get shorter under a picked bar when the date rolls over.
    val chosen = picked?.let { slots.getOrNull(it) }
    val averages = slots.map { StepTrends.average(state.days, it.from, it.until) }
    val value = StepTrends.average(state.days, slots.first().from, slots.last().until)
    val resources = LocalResources.current
    Metric(measure.text(value, me), stringResource(TodayR.string.today_average_a_day), unit = measure.unit(me, resources), style = MaterialTheme.typography.displaySmall)
    val scaled = { steps: Long -> measure.value(steps, me) / measure.perUnit(me) }
    BarGraph(
        averages.map(scaled), slots.map { it.label }, stringResource(TodayR.string.today_daily_measure, stringResource(measure.label).lowercase(), span.title(state.today, back)),
        Modifier.padding(top = 10.dp), selected = picked, onSelect = { picked = it },
        tip = { Tip(measure.amount(averages[it], me, resources), slotName(slots[it], span, state.today, resources)) },
        goal = GoalLine(scaled(me.stepGoal.toLong()), stringResource(TodayR.string.today_goal_value, measure.text(me.stepGoal.toLong(), me))), height = 170.dp,
    )
    if (chosen != null && span != Span.YEAR && chosen.from <= state.today) {
        MeelButton(stringResource(TodayR.string.today_open_this_day), { onOpenDay(chosen.from) }, Modifier.padding(top = 12.dp), ButtonKind.SECONDARY)
    }
}

private fun slotName(slot: Slot, span: Span, today: LocalDate, resources: Resources) =
    if (span == Span.YEAR) resources.getString(TodayR.string.today_daily_average_in, slot.from.format(DateTimeFormatter.ofPattern("MMMM"))) else Format.day(slot.from, today)

/** The daily average against the period before. */
@Composable
private fun Comparison(state: StepsState, span: Span, back: Int, measure: StepMeasure) {
    val (now, before) = listOf(back, back + 1).map { at -> span.slots(state.today, at).let { StepTrends.average(state.days, it.first().from, it.last().until) } }
    val isKnown = now > 0 && before > 0
    val me = state.profile
    val colors = MaterialTheme.colorScheme
    val change = now - before
    val words = span.words()
    val resources = LocalResources.current
    MeelCard {
        CardTitle(stringResource(if (!isKnown) words.against else if (change >= 0) TodayR.string.today_moving_more else TodayR.string.today_moving_less))
        Note(
            if (!isKnown) {
                stringResource(words.fillsIn)
            } else {
                stringResource(if (change >= 0) words.more else words.less, measure.amount(abs(change), me, resources))
            },
        )
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            val top = maxOf(now, before, 1).toFloat()
            Bar(span.title(state.today, back), if (now > 0) measure.text(now, me) else Format.EMPTY, now / top, colors.secondary)
            Bar(span.title(state.today, back + 1), if (before > 0) measure.text(before, me) else Format.EMPTY, before / top, colors.surfaceContainerHighest)
        }
    }
}

/** The sentences that name the kind of period. */
private class SpanWords(@StringRes val against: Int, @StringRes val fillsIn: Int, @StringRes val more: Int, @StringRes val less: Int)

private fun Span.words() = when (this) {
    Span.WEEK -> SpanWords(TodayR.string.today_against_week, TodayR.string.today_fills_weeks, TodayR.string.today_more_than_week, TodayR.string.today_less_than_week)
    Span.MONTH -> SpanWords(TodayR.string.today_against_month, TodayR.string.today_fills_months, TodayR.string.today_more_than_month, TodayR.string.today_less_than_month)
    Span.YEAR -> SpanWords(TodayR.string.today_against_year, TodayR.string.today_fills_years, TodayR.string.today_more_than_year, TodayR.string.today_less_than_year)
}

/** The value stands beside the bar, so a short bar keeps its true length. */
@Composable
private fun Bar(label: String, value: String, share: Float, fill: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(26.dp)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceAtLeast(0.02f)).clip(MaterialTheme.shapes.small).background(fill))
            }
            Text(value, Modifier.width(64.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
        }
    }
}
