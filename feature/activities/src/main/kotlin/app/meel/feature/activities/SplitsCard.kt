package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.model.Format
import kotlin.math.roundToInt

/** Longer bar means faster. The quickest full split is blue. */
@Composable
internal fun Splits(state: ActivityState) = MeelCard {
    val colors = MaterialTheme.colorScheme
    val units = state.profile.units
    val speeds = state.splits.map { it.distanceM / it.movingMillis.coerceAtLeast(1) }
    val top = speeds.max()
    val quickest = state.splits.filter { it.distanceM == state.splitM }.takeIf { it.size > 1 }?.minByOrNull { it.movingMillis }
    CardTitle("Splits")
    val perRow = (state.splitM / units.splitM).roundToInt()
    if (perRow > 1) Note("This way is so long that each row covers ${Format.count(perRow.toLong())} ${Format.distanceUnit(units)}.", Modifier.padding(bottom = 8.dp))
    val labelWidth = if (perRow > 1) 48.dp else 32.dp
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
        val head = MaterialTheme.typography.labelMedium
        Text(Format.distanceUnit(units), Modifier.width(labelWidth), colors.onSurfaceVariant, style = head)
        Spacer(Modifier.weight(1f))
        Text("Pace", Modifier.width(56.dp), colors.onSurfaceVariant, textAlign = TextAlign.End, style = head)
        Text("Climb", Modifier.width(56.dp), colors.onSurfaceVariant, textAlign = TextAlign.End, style = head)
    }
    state.splits.forEachIndexed { i, split ->
        Row(
            Modifier.fillMaxWidth().height(40.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            val isWhole = split.distanceM == state.splitM
            Text(if (isWhole) "${split.index * perRow}" else Format.distance(split.distanceM, units, 1), Modifier.width(labelWidth), style = MaterialTheme.typography.titleSmall)
            Box(Modifier.weight(1f).height(26.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth((speeds[i] / top).toFloat().coerceIn(0.06f, 1f)).clip(MaterialTheme.shapes.small)
                        .background(if (split == quickest) colors.secondary else colors.surfaceContainerHighest),
                )
            }
            Text(Format.pace(split.movingMillis, split.distanceM, units), Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            Text(
                "+${Format.climb(split.climbM, units)} ${Format.climbUnit(units)}", Modifier.width(56.dp), colors.onSurfaceVariant,
                textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
