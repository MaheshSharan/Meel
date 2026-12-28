package app.meel.feature.progress

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.ListRow
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.Tip
import app.meel.core.design.axisNumber
import app.meel.core.design.card
import app.meel.core.design.contours
import app.meel.core.design.pressable
import app.meel.core.model.Activity
import app.meel.core.model.Format
import app.meel.core.model.Span
import app.meel.feature.progress.R as ProgressR
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Minutes while the tallest bar is under two hours, hours from there, never both. */
private fun timeAxis(longest: Double, resources: Resources): (Double) -> String {
    val inHours = longest > 120
    return {
        if (it <= 0) "0" else if (inHours) resources.getString(ProgressR.string.progress_axis_hours, axisNumber(it / 60)) else resources.getString(ProgressR.string.progress_axis_minutes, axisNumber(it))
    }
}

/** The total of the period, how it compares, and a bar for each day or month. */
@Composable
internal fun TrendCard(state: ProgressState, span: Span, back: Int, measure: Measure) = MeelCard {
    val me = state.profile
    var picked by rememberSaveable(span, back, measure) { mutableStateOf<Int?>(null) }
    val slots = span.slots(state.today, back)
    val bars = slots.map { state.within(it.from, it.until) }
    val before = span.comparedWith(state.today, back).let { state.within(it.start, it.endInclusive) }
    val now = bars.flatten()
    val resources = LocalResources.current
    Text(measure.text(now, me, resources), style = MaterialTheme.typography.displaySmall)
    val compared = when (span) {
        Span.WEEK -> if (back == 0) ProgressR.string.progress_than_last_week else ProgressR.string.progress_than_week_before
        Span.MONTH -> if (back == 0) ProgressR.string.progress_than_last_month else ProgressR.string.progress_than_month_before
        Span.YEAR -> if (back == 0) ProgressR.string.progress_than_last_year else ProgressR.string.progress_than_year_before
    }
    Note(stringResource(compared, measure.change(now, before, me, resources)))
    BarGraph(
        bars.map { measure.value(it, me) }, slots.map { it.label }, stringResource(ProgressR.string.progress_chart_name, stringResource(measure.label), span.title(state.today, back)),
        Modifier.padding(top = 10.dp), selected = picked, onSelect = { picked = it },
        tip = {
            val pattern = if (span == Span.YEAR) "MMMM" else "EEE d MMM"
            Tip(measure.text(bars[it], me, resources), slots[it].from.format(DateTimeFormatter.ofPattern(pattern)))
        },
        height = 160.dp,
        // One unit for the whole axis: the chart's top value decides it.
        axis = if (measure == Measure.TIME) timeAxis(bars.maxOf { measure.value(it, me) }, resources) else ::axisNumber,
    )
}

@Composable
internal fun PeriodCard(state: ProgressState, inside: List<Activity>) = MeelCard {
    val units = state.profile.units
    CardTitle(stringResource(ProgressR.string.progress_in_period))
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
        Metric("${inside.size}", stringResource(ProgressR.string.progress_activities), Modifier.weight(1f))
        Metric(Format.hoursMinutes(inside.sumOf { it.movingMillis }), stringResource(ProgressR.string.progress_moving_time), Modifier.weight(1.4f))
        Metric(Format.climb(inside.sumOf { it.climbM ?: 0.0 }, units), stringResource(ProgressR.string.progress_climb), Modifier.weight(1f), Format.climbUnit(units))
    }
}

@Composable
internal fun LoadCard(state: ProgressState, inside: List<Activity>, from: LocalDate, until: LocalDate) = MeelCard {
    val loads = inside.mapNotNull { it.load }
    CardTitle(stringResource(ProgressR.string.progress_load))
    if (loads.isEmpty()) {
        Note(stringResource(ProgressR.string.progress_load_empty))
        return@MeelCard
    }
    val weeks = ((ChronoUnit.DAYS.between(from, minOf(until, state.today)) + 1) / 7.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
        Metric(Format.count(loads.sum().toLong()), stringResource(ProgressR.string.progress_total), Modifier.weight(1f))
        Metric(Format.count((loads.sum() / weeks).toLong()), stringResource(ProgressR.string.progress_a_week), Modifier.weight(1f))
    }
    Note(stringResource(ProgressR.string.progress_load_explained), Modifier.padding(top = 10.dp))
}

@Composable
internal fun Bests(state: ProgressState, onOpen: (Long) -> Unit) {
    CardTitle(stringResource(ProgressR.string.progress_bests), Modifier.padding(top = 10.dp))
    if (state.bests.isEmpty()) {
        Note(stringResource(ProgressR.string.progress_bests_empty))
        return
    }
    state.bests.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { best ->
                val date = state.activity(best.activityId)?.date
                Column(Modifier.weight(1f).pressable { onOpen(best.activityId) }.card().padding(14.dp), Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_trophy), null, Modifier.padding(end = 6.dp).size(18.dp), MaterialTheme.colorScheme.tertiary)
                        Text(Format.raceName(best.distanceM), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(Format.duration(best.movingMillis), style = MaterialTheme.typography.headlineSmall)
                    Note(date?.let { Format.date(it) } ?: Format.EMPTY)
                }
            }
            if (pair.size == 1) Column(Modifier.weight(1f)) {}
        }
    }
}

@Composable
internal fun HeatmapCard(onHeatmap: () -> Unit) {
    Column(Modifier.fillMaxWidth().card().contours().padding(horizontal = 18.dp, vertical = 8.dp)) {
        ListRow(stringResource(ProgressR.string.progress_heatmap), subtitle = stringResource(ProgressR.string.progress_heatmap_text), icon = R.drawable.ic_map_trifold, onClick = onHeatmap)
    }
}
