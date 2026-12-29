package app.meel.feature.activities

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.ButtonKind
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Stepper
import app.meel.core.model.Cut
import app.meel.core.model.Format
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Cutting
import app.meel.core.tracking.Piece
import kotlin.math.cos
import kotlin.math.roundToInt

/** A step moves an end by about this many points, which is as many seconds of a recording. */
private const val STEP_POINTS = 5

private enum class Mode(val label: Int, val hint: Int, val question: Int, val confirm: Int) {
    TRIM(R.string.cut_trim, R.string.cut_hint, R.string.cut_confirm_title, R.string.cut_confirm),
    CROP(R.string.cut_crop, R.string.cut_hint_crop, R.string.cut_crop_title, R.string.cut_crop_confirm),
    SPLIT(R.string.cut_split, R.string.cut_hint_split, R.string.cut_split_title, R.string.cut_split_confirm),
}

/** Takes parts off an activity with a route. Nothing changes before the question at the end. */
@Composable
internal fun CutScreen(state: ActivityState, onBack: () -> Unit, onCut: (Cut) -> Unit) {
    BackHandler(onBack = onBack)
    val points = state.trace.points
    val last = points.lastIndex
    var mode by rememberSaveable { mutableStateOf(Mode.TRIM) }
    var from by rememberSaveable { mutableIntStateOf(0) }
    var to by rememberSaveable { mutableIntStateOf(last) }
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val cut: Cut = when (mode) {
        Mode.TRIM -> Cut.Trim(from, to)
        Mode.CROP -> Cut.Crop(from, to)
        Mode.SPLIT -> Cut.Split(from)
    }
    val isTrim = mode == Mode.TRIM
    val pieces = remember(cut, state.activity) { Cutting.apply(cut, state.activity, points, state.trace.laps, state.trace.heart) }
    Page(
        stringResource(R.string.cut_title), onBack = onBack,
        bottom = { MeelButton(stringResource(mode.confirm), { isAsking = true }, kind = ButtonKind.DANGER, isEnabled = pieces.isNotEmpty()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Choice(Mode.entries.map { it to stringResource(it.label) }, mode, {
                mode = it
                // Each starts where it takes nothing, or a middle part that is easy to move.
                from = when (it) {
                    Mode.TRIM -> 0
                    Mode.CROP -> last / 3
                    Mode.SPLIT -> last / 2
                }
                to = if (it == Mode.CROP) last * 2 / 3 else last
            })
            val kept = when (mode) {
                Mode.TRIM -> listOf(from..to)
                Mode.CROP -> listOf(0..from, to..last)
                Mode.SPLIT -> listOf(0..from)
            }
            Way(points, kept, if (mode == Mode.SPLIT) listOf(from) else listOf(from, to))
            Note(stringResource(mode.hint))
            val colors = MaterialTheme.colorScheme
            if (mode == Mode.SPLIT) {
                Slider(
                    from.toFloat(), { from = it.roundToInt() }, valueRange = 0f..last.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.secondary, inactiveTrackColor = colors.surfaceContainerHigh),
                )
                End(state, points[from], stringResource(R.string.cut_point), from, 1..<last) { from = it }
            } else {
                RangeSlider(
                    value = from.toFloat()..to.toFloat(),
                    onValueChange = {
                        from = it.start.roundToInt()
                        to = it.endInclusive.roundToInt()
                    },
                    valueRange = 0f..last.toFloat(),
                    // Blue is what stays, between the ends for a trim and outside them for a crop.
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = if (isTrim) colors.secondary else colors.surfaceContainerHigh,
                        inactiveTrackColor = if (isTrim) colors.surfaceContainerHigh else colors.secondary,
                    ),
                )
                End(state, points[from], stringResource(R.string.cut_start), from, 0..to - 1) { from = it }
                End(state, points[to], stringResource(R.string.cut_end), to, from + 1..last) { to = it }
            }
            Result(state, pieces)
        }
    }
    if (isAsking && pieces.isNotEmpty()) {
        ConfirmDialog(
            stringResource(mode.question), warning(state, pieces), stringResource(mode.confirm),
            { onCut(cut) }, { isAsking = false },
        )
    }
}

/** One end of the chosen stretch, moved a little at a time. */
@Composable
private fun End(state: ActivityState, point: TrackPoint, name: String, at: Int, range: IntRange, onMove: (Int) -> Unit) {
    val units = state.profile.units
    Stepper(
        stringResource(R.string.cut_at, stringResource(R.string.value_unit, Format.distance(point.distanceM, units), Format.distanceUnit(units))), name,
        onLess = { onMove((at - STEP_POINTS).coerceIn(range)) }.takeIf { at > range.first },
        onMore = { onMove((at + STEP_POINTS).coerceIn(range)) }.takeIf { at < range.last },
    )
}

@Composable
private fun Result(state: ActivityState, pieces: List<Piece>) {
    if (pieces.isEmpty()) {
        Note(stringResource(R.string.cut_too_short))
        return
    }
    MeelCard {
        val names = if (pieces.size > 1) listOf(R.string.cut_first, R.string.cut_second) else listOf(R.string.cut_kept)
        pieces.zip(names).forEach { (piece, name) -> Line(stringResource(name), amount(state, piece.activity.distanceM, piece.activity.movingMillis)) }
        if (pieces.size == 1) Line(stringResource(R.string.cut_removed), removed(state, pieces))
    }
}

@Composable
private fun Line(name: String, amount: String) = Column(Modifier.padding(vertical = 6.dp)) {
    Note(name)
    Text(amount, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun amount(state: ActivityState, meters: Double, millis: Long): String {
    val units = state.profile.units
    return stringResource(R.string.cut_amount, Format.distance(meters, units), Format.distanceUnit(units), Format.duration(millis))
}

/** The distance and moving time that no part keeps. */
@Composable
private fun removed(state: ActivityState, pieces: List<Piece>): String = amount(
    state,
    (state.activity.distanceM - pieces.sumOf { it.activity.distanceM }).coerceAtLeast(0.0),
    (state.activity.movingMillis - pieces.sumOf { it.activity.movingMillis }).coerceAtLeast(0),
)

/** Everything that will be gone afterwards. */
@Composable
private fun warning(state: ActivityState, pieces: List<Piece>): String {
    val activity = state.activity
    return listOfNotNull(
        if (pieces.size > 1) stringResource(R.string.cut_split_gone) else stringResource(R.string.cut_gone, removed(state, pieces)),
        stringResource(R.string.cut_drops_steps).takeIf { activity.steps != null },
        stringResource(R.string.cut_drops_heart).takeIf { activity.averageHeart != null && state.trace.heart.isEmpty() },
        stringResource(R.string.cut_keeps_route).takeIf { state.isRouteSaved },
    ).joinToString(" ")
}

/** The shape of the way, what is [kept] in blue and a dot at each of [ends]. The slider below says the same for a screen reader. */
@Composable
private fun Way(points: List<TrackPoint>, kept: List<IntRange>, ends: List<Int>) {
    val colors = MaterialTheme.colorScheme
    MeelCard {
        Canvas(Modifier.fillMaxWidth().aspectRatio(4 / 3f).clearAndSetSemantics {}) {
            val squeeze = cos(Math.toRadians(points[0].latitude))
            val west = points.minOf { it.longitude }
            val east = points.maxOf { it.longitude }
            val south = points.minOf { it.latitude }
            val north = points.maxOf { it.latitude }
            val wide = ((east - west) * squeeze).coerceAtLeast(1e-6)
            val high = (north - south).coerceAtLeast(1e-6)
            val margin = 8.dp.toPx()
            val scale = minOf((size.width - 2 * margin) / wide, (size.height - 2 * margin) / high)
            val left = (size.width - wide * scale) / 2
            val top = (size.height - high * scale) / 2
            fun at(point: TrackPoint) =
                Offset((left + (point.longitude - west) * squeeze * scale).toFloat(), (top + (north - point.latitude) * scale).toFloat())
            fun line(range: IntRange) = Path().apply {
                range.forEach { i -> at(points[i]).let { if (i == range.first) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(line(points.indices), colors.outlineVariant, style = stroke(4.dp.toPx()))
            kept.forEach { drawPath(line(it), colors.secondary, style = stroke(5.dp.toPx())) }
            ends.forEach { drawCircle(colors.onSurface, 6.dp.toPx(), at(points[it])) }
        }
    }
}
