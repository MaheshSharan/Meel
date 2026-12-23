package app.meel.core.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.model.Format
import app.meel.core.model.Lap
import kotlin.math.sin

/** The one surface of the app: grey, thin edge, 16 dp corners. */
@Composable
fun Modifier.card(): Modifier = clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)

@Composable
fun MeelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().card().padding(18.dp), content = content)

/** Height lines of a hill, very faint. */
@Composable
fun Modifier.contours(): Modifier {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    return drawBehind {
        repeat(9) { ring ->
            val path = Path()
            for (step in 0..72) {
                val angle = step / 72f * 2 * Math.PI.toFloat()
                val radius = (26 + ring * 24).dp.toPx() * (1 + 0.16f * sin(angle * 3 + ring * 0.35f) + 0.07f * sin(angle * 5 - ring * 0.5f))
                val spot = Offset(size.width * 0.86f + radius * 1.25f * kotlin.math.cos(angle), size.height * 0.22f + radius * sin(angle))
                if (step == 0) path.moveTo(spot.x, spot.y) else path.lineTo(spot.x, spot.y)
            }
            drawPath(path, color, style = Stroke(1.2.dp.toPx()))
        }
    }
}

@Composable
fun MetricCard(@DrawableRes icon: Int, value: String, label: String, modifier: Modifier = Modifier, unit: String? = null) {
    Row(modifier.card().padding(14.dp).semantics(mergeDescendants = true) {}) {
        Metric(value, label, Modifier.weight(1f), unit, MaterialTheme.typography.headlineSmall)
        Icon(painterResource(icon), null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Number, lap time, change against the lap before, clock. A minus means faster. */
@Composable
fun LapRow(lap: Lap, before: Lap?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(lap.number.toString().padStart(2, '0'), Modifier.weight(0.6f), style = type.titleMedium)
        Column(Modifier.weight(1.5f)) {
            Text("+${Format.duration(lap.lapMillis)}.${Format.hundredths(lap.lapMillis)}", color = colors.onSurfaceVariant, style = type.titleMedium)
            if (before != null) {
                val change = lap.lapMillis - before.lapMillis
                val size = kotlin.math.abs(change)
                Text(
                    "${if (change < 0) "−" else "+"}${Format.duration(size)}.${Format.hundredths(size)} ${if (change < 0) "faster" else "slower"}",
                    color = if (change < 0) colors.tertiary else colors.error, style = type.labelMedium,
                )
            }
        }
        Text("${Format.duration(lap.totalMillis)}.${Format.hundredths(lap.totalMillis)}", style = type.titleMedium)
    }
}

/** Equal cards, two in a row. */
@Composable
fun CardGrid(cards: List<@Composable RowScope.() -> Unit>, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        cards.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { it() }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, fill: Color = MaterialTheme.colorScheme.surfaceContainerHigh, color: Color = MaterialTheme.colorScheme.onSurface) = Text(
    text, modifier.clip(CircleShape).background(fill).padding(horizontal = 12.dp, vertical = 5.dp), color, style = MaterialTheme.typography.labelMedium,
)

@Composable
fun IconNote(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) = Row(
    modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Icon(painterResource(icon), null, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
