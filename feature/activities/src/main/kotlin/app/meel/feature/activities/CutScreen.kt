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

/** Takes parts off an activity with a route. Nothing changes before the question at the end. */
@Composable
internal fun CutScreen(state: ActivityState, onBack: () -> Unit, onCut: (Cut) -> Unit) {
    BackHandler(onBack = onBack)
    val points = state.trace.points
    val last = points.lastIndex
    var from by rememberSaveable { mutableIntStateOf(0) }
    var to by rememberSaveable { mutableIntStateOf(last) }
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val cut: Cut = Cut.Trim(from, to)
    val pieces = remember(cut, state.activity) { Cutting.apply(cut, state.activity, points, state.trace.laps, state.trace.heart) }
    Page(
        stringResource(R.string.cut_title), onBack = onBack,
        bottom = { MeelButton(stringResource(R.string.cut_confirm), { isAsking = true }, kind = ButtonKind.DANGER, isEnabled = pieces.isNotEmpty()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Way(points, from..to)
            Note(stringResource(R.string.cut_hint))
            val colors = MaterialTheme.colorScheme
            RangeSlider(
                value = from.toFloat()..to.toFloat(),
                onValueChange = {
                    from = it.start.roundToInt()
                    to = it.endInclusive.roundToInt()
                },
                valueRange = 0f..last.toFloat(),
                colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.secondary, inactiveTrackColor = colors.surfaceContainerHigh),
            )
            End(state, points[from], stringResource(R.string.cut_start), from, 0..to - 1) { from = it }
            End(state, points[to], stringResource(R.string.cut_end), to, from + 1..last) { to = it }
            Result(state, pieces)
        }
    }
    if (isAsking && pieces.isNotEmpty()) {
        ConfirmDialog(
            stringResource(R.string.cut_confirm_title), warning(state, pieces), stringResource(R.string.cut_confirm),
            { onCut(cut) }, { isAsking = false },
        )
    }
}

/** One end of the chosen stretch, moved a little at a time. */
@Composable
private fun End(state: ActivityState, point: TrackPoint, name: String, at: Int, range: IntRange, onMove: (Int) -> Unit) {
    val units = state.profile.units
    Stepper(
        stringResource(R.string.cut_at, "${Format.distance(point.distanceM, units)} ${Format.distanceUnit(units)}"), name,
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
        pieces.forEach {
            Line(stringResource(R.string.cut_kept), amount(state, it.activity.distanceM, it.activity.movingMillis))
        }
        Line(stringResource(R.string.cut_removed), removed(state, pieces))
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
        stringResource(R.string.cut_gone, removed(state, pieces)),
        stringResource(R.string.cut_drops_steps).takeIf { activity.steps != null },
        stringResource(R.string.cut_drops_heart).takeIf { activity.averageHeart != null && state.trace.heart.isEmpty() },
        stringResource(R.string.cut_keeps_route).takeIf { state.isRouteSaved },
    ).joinToString(" ")
}

/** The shape of the way, the [chosen] stretch of it in blue. The slider below says the same for a screen reader. */
@Composable
private fun Way(points: List<TrackPoint>, chosen: IntRange) {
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
            drawPath(line(chosen), colors.secondary, style = stroke(5.dp.toPx()))
            drawCircle(colors.onSurface, 6.dp.toPx(), at(points[chosen.first]))
            drawCircle(colors.onSurface, 6.dp.toPx(), at(points[chosen.last]))
        }
    }
}
