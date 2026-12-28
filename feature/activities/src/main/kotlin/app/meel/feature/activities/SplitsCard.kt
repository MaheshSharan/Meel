package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    // The columns grow with the text, and with large text the bars make room for them.
    val density = LocalDensity.current
    val showsBars = density.fontScale <= 1.3f
    val labelWidth = with(density) { if (perRow > 1) 44.sp.toDp() else 30.sp.toDp() }
    val numberWidth = with(density) { 52.sp.toDp() }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
        val head = MaterialTheme.typography.labelMedium
        Text(Format.distanceUnit(units), Modifier.width(labelWidth), colors.onSurfaceVariant, style = head)
        Spacer(Modifier.weight(1f))
        Text("Pace", Modifier.width(numberWidth), colors.onSurfaceVariant, textAlign = TextAlign.End, style = head)
        Text("Climb", Modifier.width(numberWidth), colors.onSurfaceVariant, textAlign = TextAlign.End, style = head)
    }
    state.splits.forEachIndexed { i, split ->
        val isWhole = split.distanceM == state.splitM
        val unit = Format.distanceUnit(units)
        // Said as one sentence, since the column names are not read with each row.
        val spoken = listOfNotNull(
            if (isWhole) "$unit ${split.index * perRow}" else "Last ${Format.distance(split.distanceM, units, 1)} $unit",
            "pace ${Format.pace(split.movingMillis, split.distanceM, units)} ${Format.paceUnit(units)}",
            "climb ${Format.climb(split.climbM, units)} ${Format.climbUnit(units)}",
            "fastest".takeIf { split == quickest },
        ).joinToString()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clearAndSetSemantics { contentDescription = spoken },
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text(if (isWhole) "${split.index * perRow}" else Format.distance(split.distanceM, units, 1), Modifier.width(labelWidth), style = MaterialTheme.typography.titleSmall)
            if (!showsBars) Spacer(Modifier.weight(1f)) else Box(Modifier.weight(1f).height(26.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth((speeds[i] / top).toFloat().coerceIn(0.06f, 1f)).clip(MaterialTheme.shapes.small)
                        .background(if (split == quickest) colors.secondary else colors.surfaceContainerHighest),
                )
            }
            Text(Format.pace(split.movingMillis, split.distanceM, units), Modifier.width(numberWidth), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            Text(
                "+${Format.climb(split.climbM, units)} ${Format.climbUnit(units)}", Modifier.width(numberWidth), colors.onSurfaceVariant,
                textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
