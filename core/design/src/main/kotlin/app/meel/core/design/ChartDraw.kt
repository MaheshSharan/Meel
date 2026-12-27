package app.meel.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

/** What the bubble over a chosen bar or point says. */
data class Tip(val value: String, val note: String)

private val BUBBLE = 46.dp
private val LABELS = 22.dp
private val AXIS_GAP = 6.dp

/** Colours and type of every chart, read once from the theme. */
internal class ChartStyle(
    val measurer: TextMeasurer,
    val label: TextStyle,
    val strong: TextStyle,
    val grid: Color,
    val edge: Color,
    val guide: Color,
    val bubble: Color,
)

@Composable
internal fun chartStyle(): ChartStyle {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    return ChartStyle(
        rememberTextMeasurer(), type.labelSmall.copy(color = colors.onSurfaceVariant), type.titleSmall.copy(color = colors.onSurface),
        colors.outlineVariant, colors.outline, colors.onSurface, colors.surfaceContainerHighest,
    )
}

/** The part of the canvas that holds the bars or lines. */
internal class Plot(val width: Float, val top: Float, val bottom: Float) {
    val height get() = bottom - top
}

/** Width taken by the values at the right. Drawing and touch must agree on it. */
@Composable
internal fun sideWidth(style: ChartStyle, values: List<String>): Float {
    val widest = values.maxOfOrNull { style.measurer.measure(it, style.label).size.width } ?: return 0f
    return widest + with(LocalDensity.current) { AXIS_GAP.toPx() }
}

/** Room for the bubble above, the labels below and the values at the right. */
internal fun DrawScope.plot(side: Float, hasBubble: Boolean, hasLabels: Boolean): Plot {
    return Plot(size.width - side, if (hasBubble) BUBBLE.toPx() else 0f, size.height - if (hasLabels) LABELS.toPx() else 0f)
}

/** Height that a chart needs around its plot. */
internal fun chartExtra(hasBubble: Boolean, hasLabels: Boolean) = (if (hasBubble) BUBBLE else 0.dp) + (if (hasLabels) LABELS else 0.dp)

/** Three lines with their values: bottom, middle and top, listed in that order. */
internal fun DrawScope.grid(style: ChartStyle, plot: Plot, values: List<String>) {
    values.forEachIndexed { i, value ->
        val y = plot.bottom - plot.height * i / (values.size - 1)
        drawLine(style.grid, Offset(0f, y), Offset(plot.width, y), 1.dp.toPx())
        val text = style.measurer.measure(value, style.label)
        val top = (y - text.size.height / 2f).coerceAtMost(size.height - text.size.height)
        drawText(text, topLeft = Offset(size.width - text.size.width, top))
    }
}

/** Labels under their own bar or point, moved inward at the edges. */
internal fun DrawScope.labels(style: ChartStyle, plot: Plot, labels: List<String>, x: (Int) -> Float) {
    labels.forEachIndexed { i, label ->
        if (label.isEmpty()) return@forEachIndexed
        val text = style.measurer.measure(label, style.label)
        drawText(text, topLeft = Offset(clampStart(x(i), text.size.width.toFloat(), plot.width), size.height - text.size.height))
    }
}

/** A dotted line up from the chosen place, with its value in a bubble on top. */
internal fun DrawScope.guide(style: ChartStyle, plot: Plot, x: Float, tip: Tip) {
    val dots = PathEffect.dashPathEffect(floatArrayOf(1f, 5.dp.toPx()))
    drawLine(style.guide, Offset(x, plot.top), Offset(x, plot.bottom), 2.dp.toPx(), StrokeCap.Round, dots)
    val value = style.measurer.measure(tip.value, style.strong)
    val note = style.measurer.measure(tip.note, style.label)
    val pad = 10.dp.toPx()
    val width = maxOf(value.size.width, note.size.width) + 2 * pad
    val left = clampStart(x, width, plot.width)
    drawRoundRect(style.bubble, Offset(left, 0f), Size(width, plot.top - 4.dp.toPx()), CornerRadius(8.dp.toPx()))
    drawText(value, topLeft = Offset(left + (width - value.size.width) / 2, 3.dp.toPx()))
    drawText(note, topLeft = Offset(left + (width - note.size.width) / 2, 3.dp.toPx() + value.size.height))
}
