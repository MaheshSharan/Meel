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
    val along = { count: Int ->
        { i: Int -> "${Format.distance(trace.lengthM * (i + 0.5) / count, units, 1)} ${Format.distanceUnit(units)}" }
    }
    if (trace.paceAlong.size > 2) {
        val pace = trace.paceAlong.map { (it * units.splitM).toFloat() }
        val say = { millis: Float -> Format.duration(millis.toLong()) }
        val average = state.activity.movingMillis / (state.activity.distanceM / units.splitM).coerceAtLeast(0.001)
        ChartCard(Series("Pace", pace, say, Format.paceUnit(units), colors.secondary, along(pace.size), isFlipped = true)) {
            "Fastest ${say(pace.min())}, average ${say(average.toFloat())}, slowest ${say(pace.max())} ${Format.paceUnit(units)}"
        }
    }
    if (trace.beats.size > 2) {
        val start = trace.heart.first().atMillis
        val length = trace.heart.last().atMillis - start
        val at = { i: Int -> Format.duration(length * i / (trace.beats.size - 1)) }
        ChartCard(Series("Heart rate", trace.beats, { "${it.toInt()}" }, "bpm", colors.error, at)) {
            "${trace.heart.minOf { it.bpm }} to ${trace.heart.maxOf { it.bpm }} bpm"
        }
    }
    if (trace.heights.size > 2) Heights(state, along(trace.heights.size))
}

@Composable
private fun Heights(state: ActivityState, place: (Int) -> String) {
    val units = state.profile.units
    val unit = Format.climbUnit(units)
    val say = { meters: Float -> Format.climb(meters.toDouble(), units) }
    val source = when (state.activity.climbSource) {
        ClimbSource.TERRAIN -> "Terrain data © Mapterhorn"
        ClimbSource.FILE -> "From the imported file"
        ClimbSource.GPS, ClimbSource.NONE -> "From GPS, corrected once you are online"
    }
    val heights = state.trace.heights
    ChartCard(Series("Height", heights, say, unit, MaterialTheme.colorScheme.onSurfaceVariant, place)) {
        "${say(heights.min())} to ${say(heights.max())} $unit. $source"
    }
}

@Composable
private fun ChartCard(series: Series, note: () -> String) = MeelCard {
    var picked by rememberSaveable(series.title) { mutableStateOf<Int?>(null) }
    val values = series.values
    CardTitle("${series.title}, ${series.unit}")
    val last = values.lastIndex
    LineGraph(
        listOf(Line(series.title, values, series.color, isFilled = true)), values.size,
        Scale(values.min(), values.max(), series.isFlipped, series.say), "${series.title} over the activity",
        labels = List(values.size) { if (it == 0 || it == last / 2 || it == last) series.place(it) else "" },
        selected = picked, onSelect = { picked = it }, tip = { Tip("${series.say(values[it])} ${series.unit}", series.place(it)) },
    )
    Note(note(), Modifier.padding(top = 8.dp))
}
