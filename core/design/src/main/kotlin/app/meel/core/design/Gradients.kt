package app.meel.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Soft black, white and grey fades. Every gradient surface of the app comes from here. */
object Fades {
    /** Cards and sheets, lit from the top. */
    val surface: Brush
        @Composable @ReadOnlyComposable
        get() {
            val colors = MaterialTheme.colorScheme
            return if (LocalIsDark.current) Brush.verticalGradient(listOf(lerp(colors.surfaceContainer, colors.surfaceContainerHigh, 0.55f), colors.surfaceContainer))
            else Brush.verticalGradient(listOf(Color.White, colors.surfaceContainer))
        }

    /** The one main action of a screen. */
    val action: Brush
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDark.current) Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE1E9)))
        else Brush.verticalGradient(listOf(Color(0xFF34373F), Color(0xFF0C0D10)))

    /** From clear to the page colour, for text over a map. */
    val veil: Brush
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.background.let { Brush.verticalGradient(listOf(it.copy(alpha = 0.82f), it.copy(alpha = 0f))) }

    /** From clear to the page, where a picture ends and the page goes on. */
    val floor: Brush
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.background.let { Brush.verticalGradient(listOf(it.copy(alpha = 0f), it)) }
}

/** A pool of light behind Meelo. */
@Composable
fun Modifier.glow(): Modifier {
    val light = if (LocalIsDark.current) Color(0xFF7C88A6).copy(alpha = 0.34f) else Color(0xFF8E9AB5).copy(alpha = 0.30f)
    return drawBehind {
        val radius = size.maxDimension * 0.72f
        val middle = Offset(size.width / 2, size.height * 0.52f)
        drawCircle(Brush.radialGradient(listOf(light, light.copy(alpha = 0f)), middle, radius), radius, middle)
    }
}
