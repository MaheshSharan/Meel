package app.meel.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val DIMMED = 0.45f

/** Grows from 0 to 1, and again from 0 when [key] changes. It follows the phone's animation speed. */
@Composable
internal fun grow(key: Any?): Animatable<Float, *> {
    // A new one for each key: one that has already reached 1 would not move again.
    val growth = remember(key) { Animatable(0f) }
    LaunchedEffect(growth) { growth.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    return growth
}

/** A goal drawn as a dashed line across the bars. */
data class GoalLine(val value: Double, val label: String)

/**
 * Bars with values at the side. [labels] has one entry a bar and may leave entries empty.
 * With [onSelect] a tap or slide picks a bar, and [tip] says what the bubble over it shows.
 */
@Composable
fun BarGraph(
    values: List<Double>,
    labels: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    /** What the numbers belong to, where [description] does not already say it. The bars grow again when it changes. */
    period: Any? = null,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    tip: (Int) -> Tip = { Tip(axisNumber(values[it]), labels[it]) },
    goal: GoalLine? = null,
    /** Drawn in the accent colour, for the current hour or day. */
    marked: Int? = null,
    /** One colour for every bar, for a chart that says nothing by colour. */
    tint: Color? = null,
    height: Dp = 130.dp,
    hasAxis: Boolean = true,
    axis: (Double) -> String = ::axisNumber,
) {
    if (values.isEmpty()) return
    val style = chartStyle()
    val colors = MaterialTheme.colorScheme
    val growth = grow(listOf(values.size, description, period))
    val top = niceTop(maxOf(values.maxOf { if (it.isFinite()) it else 0.0 }, goal?.value ?: 0.0))
    val isEmpty = values.all { it <= 0 } && goal == null
    val sides = if (hasAxis && !isEmpty) listOf(0.0, top / 2, top).map(axis) else emptyList()
    val side = sideWidth(style, sides)
    val hasBubble = onSelect != null
    val hasLabels = labels.any { it.isNotEmpty() }
    val chosen = selected?.takeIf { it in values.indices }
    val nothing = stringResource(R.string.design_nothing_yet)
    val spoken = "$description. ${spokenBars(values, tip, nothing)}"
    val touch = Modifier.chartTouch(spoken, values.size, chosen, onSelect, tip) { x, width -> barAt(x, width - side, values.size) }
    Canvas(modifier.fillMaxWidth().height(height + chartExtra(style, hasBubble, hasLabels)).then(touch)) {
        val plot = plot(style, side, hasBubble, hasLabels)
        val slot = plot.width / values.size
        val x = { i: Int -> slot * i + slot / 2 }
        grid(style, plot, sides)
        values.forEachIndexed { i, value ->
            // An empty place keeps a faint stub of the same colour.
            val color = tint?.let { if (value > 0) it else it.copy(alpha = 0.35f) } ?: barColor(colors, i, value, goal?.value, marked)
            val shown = if (chosen == null || chosen == i || value <= 0) color else color.copy(alpha = DIMMED)
            bar(plot, x(i), slot, (value / top * plot.height * growth.value).toFloat(), shown)
        }
        goal?.let { goalLine(style, plot, plot.bottom - (it.value / top * plot.height).toFloat(), it.label) }
        labels(style, plot, labels, x)
        chosen?.let { guide(style, plot, x(it), tip(it)) }
    }
}

private fun barColor(colors: ColorScheme, i: Int, value: Double, goal: Double?, marked: Int?): Color = when {
    value <= 0 -> colors.surfaceContainerHighest
    i == marked -> colors.secondary
    goal != null && value >= goal -> colors.tertiary
    marked != null || goal != null -> colors.outline
    else -> colors.primary
}

private fun DrawScope.bar(plot: Plot, center: Float, slot: Float, tall: Float, color: Color) {
    val width = (slot * 0.68f).coerceAtMost(40.dp.toPx())
    val height = tall.coerceAtLeast(3.dp.toPx())
    drawRoundRect(
        Brush.verticalGradient(listOf(color, color.copy(alpha = color.alpha * 0.72f)), plot.bottom - height, plot.bottom),
        Offset(center - width / 2, plot.bottom - height), Size(width, height), CornerRadius((width / 4).coerceAtMost(6.dp.toPx())),
    )
}

private fun DrawScope.goalLine(style: ChartStyle, plot: Plot, y: Float, label: String) {
    drawLine(style.edge, Offset(0f, y), Offset(plot.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
    val text = style.measurer.measure(label, style.label)
    val top = (y - text.size.height - 4.dp.toPx()).coerceAtLeast(plot.top)
    val pad = 4.dp.toPx()
    // A backing keeps the words readable where bars pass behind them.
    drawRoundRect(style.bubble, Offset(0f, top), Size(text.size.width + 2 * pad, text.size.height.toFloat()), CornerRadius(pad))
    drawText(text, topLeft = Offset(pad, top))
}
