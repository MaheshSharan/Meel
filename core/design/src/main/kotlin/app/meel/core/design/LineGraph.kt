package app.meel.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One line of a chart. It may stop before the right edge, like a day still in progress. */
class Line(val name: String, val values: List<Float>, val color: Color, val isDashed: Boolean = false, val isFilled: Boolean = false)

/** The numbers from the bottom of a chart to its top. [isFlipped] puts the smallest on top, for pace. */
class Scale(val low: Float, val high: Float, val isFlipped: Boolean = false, val text: (Float) -> String = { axisNumber(it.toDouble()) }) {
    fun share(value: Float): Float {
        val share = (value - low) / (high - low).coerceAtLeast(0.01f)
        return if (isFlipped) 1 - share else share
    }

    /** Bottom, middle and top. */
    fun sides() = listOf(0f, 0.5f, 1f).map { text(low + (high - low) * if (isFlipped) 1 - it else it) }
}

/** Lines over [count] places. [labels] has one entry a place and may leave entries empty. */
@Composable
fun LineGraph(
    lines: List<Line>,
    count: Int,
    scale: Scale,
    description: String,
    modifier: Modifier = Modifier,
    labels: List<String> = emptyList(),
    /** What the numbers belong to, where [description] does not already say it. The lines grow again when it changes. */
    period: Any? = null,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    tip: (Int) -> Tip = { Tip("", "") },
    height: Dp = 120.dp,
) {
    if (count < 2) return
    val style = chartStyle()
    val growth = grow(listOf(count, description, period))
    val sides = scale.sides()
    val side = sideWidth(style, sides)
    // Room for the dot on the first and last point.
    val edge = with(LocalDensity.current) { 5.dp.toPx() }
    val hasBubble = onSelect != null
    val chosen = selected?.takeIf { it in 0 until count }
    val nothing = stringResource(R.string.design_line_nothing)
    val range = stringResource(R.string.design_line_range)
    val spoken = (listOf(description) + lines.map { spokenLine(it, scale, nothing, range) }).joinToString(". ")
    val touch = Modifier.chartTouch(spoken, count, chosen, onSelect, tip) { x, width -> pointAt(x, width - side, count, edge) }
    Canvas(modifier.fillMaxWidth().height(height + chartExtra(style, hasBubble, labels.isNotEmpty())).then(touch)) {
        val plot = plot(style, side, hasBubble, labels.isNotEmpty())
        val x = { i: Int -> edge + (plot.width - 2 * edge) * i / (count - 1) }
        val y = { value: Float -> plot.bottom - plot.height * scale.share(value) * growth.value }
        grid(style, plot, sides)
        lines.forEach { line(it, plot, x, y) }
        labels(style, plot, labels, x)
        chosen?.let { at ->
            guide(style, plot, x(at), tip(at))
            lines.forEach { line -> line.values.getOrNull(at)?.let { drawCircle(line.color, edge, Offset(x(at), y(it))) } }
        }
    }
}

private fun DrawScope.line(line: Line, plot: Plot, x: (Int) -> Float, y: (Float) -> Float) {
    if (line.values.isEmpty()) return
    val path = Path()
    line.values.forEachIndexed { i, value -> if (i == 0) path.moveTo(x(i), y(value)) else path.lineTo(x(i), y(value)) }
    if (line.isFilled) {
        val area = Path().apply {
            addPath(path)
            lineTo(x(line.values.lastIndex), plot.bottom)
            lineTo(x(0), plot.bottom)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(line.color.copy(alpha = 0.22f), line.color.copy(alpha = 0.02f)), plot.top, plot.bottom))
    }
    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx())).takeIf { line.isDashed }
    drawPath(path, line.color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes))
}

/** Says which line is which by its stroke as well as its colour. */
@Composable
fun Legend(lines: List<Line>, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(18.dp)) {
        lines.forEach { line ->
            Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Canvas(Modifier.size(20.dp, 4.dp)) {
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())).takeIf { line.isDashed }
                    drawLine(line.color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), pathEffect = dashes)
                }
                Text(line.name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
