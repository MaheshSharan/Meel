package app.meel.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What a screen reader can be told, also for a goal of zero. */
private fun Float.shown() = if (isNaN()) 0f else coerceIn(0f, 1f)

@Composable
fun ProgressTrack(progress: Float, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val colors = MaterialTheme.colorScheme
    val growth = grow(Unit)
    Box(modifier.fillMaxWidth().progressSemantics(progress.shown()).height(height).clip(CircleShape).background(colors.surfaceContainerHighest)) {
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
        modifier.progressSemantics(progress.shown()).drawBehind {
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
