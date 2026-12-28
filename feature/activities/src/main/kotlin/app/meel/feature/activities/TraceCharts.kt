package app.meel.feature.activities

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.Line
import app.meel.core.design.LineGraph
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Scale
import app.meel.core.design.Tip
import app.meel.core.model.ClimbSource
import app.meel.core.model.Format
import app.meel.core.model.Units

/** One measure over the activity: its numbers, how to say them and where each one was taken. */
private class Series(
    val title: String,
    val values: List<Float>,
    val say: (Float) -> String,
    val unit: String,
    val color: Color,
    /** Where place [i] lies, like "2.1 km" or "12:30". */
    val place: (Int) -> String,
    val isFlipped: Boolean = false,
)

@Composable
internal fun TraceCharts(state: ActivityState) {
    val trace = state.trace
    val units = state.profile.units
    val colors = MaterialTheme.colorScheme
    val valueUnit = stringResource(R.string.value_unit)
    val along = { count: Int ->
        { i: Int -> valueUnit.format(Format.distance(trace.lengthM * (i + 0.5) / count, units, 1), Format.distanceUnit(units)) }
    }
    if (trace.paceAlong.size > 2) {
        val pace = trace.paceAlong.map { (it * units.splitM).toFloat() }
        val say = { millis: Float -> Format.duration(millis.toLong()) }
        val average = state.activity.movingMillis / (state.activity.distanceM / units.splitM).coerceAtLeast(0.001)
        val note = stringResource(R.string.chart_pace_note, say(pace.min()), say(average.toFloat()), say(pace.max()), Format.paceUnit(units))
        ChartCard(Series(stringResource(R.string.chart_pace), pace, say, Format.paceUnit(units), colors.secondary, along(pace.size), isFlipped = true), note)
    }
    if (trace.beats.size > 2) {
        val at = { i: Int -> Format.duration(trace.beatTimes[i]) }
        val note = stringResource(R.string.chart_heart_note, trace.heart.minOf { it.bpm }, trace.heart.maxOf { it.bpm })
        val bpm = stringResource(R.string.unit_bpm)
        ChartCard(Series(stringResource(R.string.chart_heart), trace.beats, { "${it.toInt()}" }, bpm, colors.error, at), note)
    }
    if (trace.heights.size > 2) Heights(state, along(trace.heights.size))
}

@Composable
private fun Heights(state: ActivityState, place: (Int) -> String) {
    val units = state.profile.units
    val unit = Format.climbUnit(units)
    val say = { meters: Float -> Format.climb(meters.toDouble(), units) }
    val source = stringResource(
        when (state.activity.climbSource) {
            ClimbSource.TERRAIN -> R.string.chart_source_terrain
            ClimbSource.FILE -> R.string.chart_source_file
            ClimbSource.GPS, ClimbSource.NONE -> R.string.chart_source_gps
        },
    )
    val heights = state.trace.heights
    val note = stringResource(R.string.chart_height_note, say(heights.min()), say(heights.max()), unit, source)
    ChartCard(Series(stringResource(R.string.chart_height), heights, say, unit, MaterialTheme.colorScheme.onSurfaceVariant, place), note)
}

@Composable
private fun ChartCard(series: Series, note: String) = MeelCard {
    var picked by rememberSaveable(series.title) { mutableStateOf<Int?>(null) }
    val values = series.values
    CardTitle(stringResource(R.string.chart_title, series.title, series.unit))
    val last = values.lastIndex
    val valueUnit = stringResource(R.string.value_unit)
    LineGraph(
        listOf(Line(series.title, values, series.color, isFilled = true)), values.size,
        Scale(values.min(), values.max(), series.isFlipped, series.say), stringResource(R.string.chart_over_activity, series.title),
        labels = List(values.size) { if (it == 0 || it == last / 2 || it == last) series.place(it) else "" },
        selected = picked, onSelect = { picked = it }, tip = { Tip(valueUnit.format(series.say(values[it]), series.unit), series.place(it)) },
    )
    Note(note, Modifier.padding(top = 8.dp))
}
