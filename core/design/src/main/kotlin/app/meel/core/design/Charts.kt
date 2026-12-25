package app.meel.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
private fun grow(key: Any?): Animatable<Float, *> {
    val growth = remember { Animatable(0f) }
    LaunchedEffect(key) { growth.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    return growth
}

/** Bars with an optional dashed [goal] line. [labels] may leave entries empty. */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    goal: Double? = null,
    height: Dp = 140.dp,
    /** Drawn in the accent colour, for the current hour or day. */
    marked: Int? = null,
    hasGrid: Boolean = false,
    onSelect: ((Int) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    // The gesture outlives a change of the numbers, so it must not keep the first callback.
    val select by rememberUpdatedState(onSelect)
    val growth = grow(values.size)
    val top = maxOf(values.maxOrNull() ?: 0.0, goal ?: 0.0, 1e-9)
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        Canvas(
            Modifier.fillMaxWidth().height(height).then(
                if (onSelect == null) Modifier else Modifier.pointerInput(values.size) {
                    detectTapGestures { select?.invoke((it.x / size.width * values.size).toInt().coerceIn(values.indices)) }
                },
            ),
        ) {
            val slot = size.width / values.size
            val bar = (slot * 0.68f).coerceAtMost(44.dp.toPx())
            val radius = CornerRadius((bar / 4).coerceAtMost(6.dp.toPx()))
            if (hasGrid) {
                repeat(4) { i ->
                    val y = size.height * i / 4
                    drawLine(colors.outlineVariant, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
                }
            }
            values.forEachIndexed { i, value ->
                val tall = (value / top * size.height * growth.value).toFloat().coerceAtLeast(3.dp.toPx())
                val color = when {
                    value <= 0 -> colors.surfaceContainerHighest
                    i == marked -> colors.secondary
                    selected != null && selected != i -> colors.surfaceContainerHighest
                    goal != null && value >= goal -> colors.tertiary
                    marked != null -> colors.outline
                    else -> colors.primary
                }
                drawRoundRect(
                    Brush.verticalGradient(listOf(color, color.copy(alpha = color.alpha * 0.72f)), size.height - tall, size.height),
                    Offset(slot * i + (slot - bar) / 2, size.height - tall), Size(bar, tall), radius,
                )
            }
            if (goal != null) {
                val y = size.height - (goal / top * size.height).toFloat() + 1
                drawLine(colors.outline, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            }
        }
        Labels(labels, selected)
    }
}

@Composable
private fun Labels(labels: List<String>, selected: Int?) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        labels.forEachIndexed { i, label ->
            Text(
                // Longer than its bar is wide, a label may reach over the empty ones beside it.
                label, Modifier.weight(1f).wrapContentWidth(unbounded = true), if (i == selected) colors.onSurface else colors.onSurfaceVariant,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
            )
        }
    }
}

/** A filled line, for pace and height. */
@Composable
fun AreaChart(values: List<Float>, description: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, height: Dp = 110.dp) {
    if (values.size < 2) return
    val growth = grow(values.size)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val low = values.min()
        val range = (values.max() - low).coerceAtLeast(0.01f)
        val line = Path()
        values.forEachIndexed { i, value ->
            val x = size.width * i / (values.size - 1)
            val y = size.height * (0.92f - 0.84f * (value - low) / range * growth.value)
            if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.02f))))
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun ProgressTrack(progress: Float, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val colors = MaterialTheme.colorScheme
    val growth = grow(Unit)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(colors.surfaceContainerHighest)) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f) * growth.value).clip(CircleShape)
                .background(if (progress >= 1f) colors.tertiary else colors.secondary),
        )
    }
}

/** A ring that closes at the goal, with [content] in the middle. */
@Composable
fun GoalRing(progress: Float, modifier: Modifier = Modifier, width: Dp = 18.dp, content: @Composable BoxScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val growth = grow(Unit)
    val tone = if (progress >= 1f) colors.tertiary else colors.secondary
    Box(
        modifier.drawBehind {
            val line = Stroke(width.toPx(), cap = StrokeCap.Round)
            val inset = width.toPx() / 2
            val area = Size(size.width - width.toPx(), size.height - width.toPx())
            drawArc(colors.surfaceContainerHighest, 0f, 360f, false, Offset(inset, inset), area, style = line)
            val sweep = 360f * progress.coerceIn(0f, 1f) * growth.value
            if (sweep > 0f) drawArc(Brush.linearGradient(listOf(lerp(tone, Color.White, 0.3f), tone)), -90f, sweep, false, Offset(inset, inset), area, style = line)
        },
        Alignment.Center, content = content,
    )
}

/** Two running totals: [values] so far as a bold line, [usual] as a dashed one behind it. */
@Composable
fun PaceChart(values: List<Long>, usual: List<Long>, description: String, modifier: Modifier = Modifier, height: Dp = 120.dp) {
    val colors = MaterialTheme.colorScheme
    val slots = maxOf(values.size, usual.size)
    if (slots < 2) return
    val top = maxOf(values.maxOrNull() ?: 0, usual.maxOrNull() ?: 0, 1)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val edge = 6.dp.toPx()
        fun spot(i: Int, value: Long) = Offset(edge + (size.width - 2 * edge) * i / (slots - 1), size.height - edge - (size.height - 2 * edge) * value / top)
        fun line(numbers: List<Long>) = Path().apply {
            numbers.forEachIndexed { i, value -> spot(i, value).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        }
        val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx()))
        drawPath(line(usual), colors.outline, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes))
        if (values.isEmpty()) return@Canvas
        drawPath(line(values), colors.secondary, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(colors.secondary, edge, spot(values.lastIndex, values.last()))
    }
}
