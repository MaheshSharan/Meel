package app.meel.core.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One number of an activity. */
class Stat(val value: String, val label: String, val unit: String? = null)

/** Numbers that belong together, in one card under one heading. [footer] goes below them. */
@Composable
fun StatGroup(
    @DrawableRes icon: Int,
    title: String,
    stats: List<Stat>,
    modifier: Modifier = Modifier,
    /** One number under the other, for a card that shares its row with another. */
    isStacked: Boolean = false,
    footer: @Composable ColumnScope.() -> Unit = {},
) = MeelCard(modifier) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), colors.onSurfaceVariant)
        Text(title, Modifier.semantics { heading() }, colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
    }
    if (isStacked) {
        stats.forEachIndexed { index, it -> Metric(it.value, it.label, Modifier.padding(top = if (index == 0) 0.dp else 14.dp), it.unit, MaterialTheme.typography.headlineSmall) }
    } else {
        StatRows(stats)
    }
    footer()
}

/** Three to a row, or two by two when there are four. Fewer with large text, so no number loses digits. */
@Composable
fun StatRows(stats: List<Stat>, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    val perRow = when {
        fontScale > 1.7f -> 1
        fontScale > 1.3f || stats.size == 4 -> 2
        else -> 3
    }
    stats.chunked(perRow).forEachIndexed { index, row ->
        Row(modifier.fillMaxWidth().padding(top = if (index == 0) 0.dp else 14.dp), Arrangement.spacedBy(12.dp)) {
            row.forEach { Metric(it.value, it.label, Modifier.weight(1f), it.unit, MaterialTheme.typography.headlineSmall) }
            // Keeps the columns of a short last row under the ones above.
            if (index > 0) repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
