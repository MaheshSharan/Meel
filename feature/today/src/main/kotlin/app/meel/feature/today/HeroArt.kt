package app.meel.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.LocalIsDark
import app.meel.core.design.R

/** Meelo running along a road through a pool of dusk. */
@Composable
internal fun HeroArt(modifier: Modifier = Modifier) {
    val isDark = LocalIsDark.current
    val sky = if (isDark) Color(0xFF1B2234) else Color(0xFFE4E9F5)
    val road = MaterialTheme.colorScheme.onSurface
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pool = Path().apply {
                moveTo(w * 0.62f, 0f)
                cubicTo(w * 0.30f, h * 0.10f, w * 0.12f, h * 0.45f, w * 0.24f, h * 0.70f)
                cubicTo(w * 0.36f, h * 0.95f, w * 0.80f, h * 0.98f, w * 1.08f, h * 0.72f)
                lineTo(w * 1.08f, 0f)
                close()
            }
            drawPath(pool, Brush.verticalGradient(listOf(sky.copy(alpha = 0.15f), sky, sky.copy(alpha = 0f)), 0f, h))
            fun sweep(start: Float, lift: Float, alpha: Float, width: Float) {
                val line = Path().apply {
                    moveTo(w * 0.02f, h * start)
                    cubicTo(w * 0.30f, h * (start - lift), w * 0.62f, h * (start + 0.04f), w * 1.08f, h * (start - 0.16f))
                }
                drawPath(line, Brush.horizontalGradient(listOf(road.copy(alpha = 0f), road.copy(alpha = alpha), road.copy(alpha = alpha * 0.5f))), style = Stroke(width.dp.toPx()))
            }
            sweep(0.98f, 0.16f, 0.30f, 2f)
            sweep(1.00f, 0.08f, 0.14f, 6f)
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = if (isDark) 0.6f else 0.16f), Color.Transparent), Offset(w * 0.52f, h * 0.93f), w * 0.22f), Offset(w * 0.30f, h * 0.89f), androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.08f))
        }
        Image(painterResource(R.drawable.meelo_run_hero), null, Modifier.align(Alignment.BottomCenter).offset(x = 4.dp, y = 2.dp).size(116.dp, 128.dp))
    }
}
