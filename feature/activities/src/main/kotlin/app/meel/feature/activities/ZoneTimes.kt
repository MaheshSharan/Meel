package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.model.Format
import app.meel.core.model.HeartZone
import app.meel.core.model.HeartZones

/** How long the heart was in each zone, the hardest on top. */
@Composable
internal fun ZoneTimes(zones: HeartZones) {
    val colors = MaterialTheme.colorScheme
    MeelCard {
        Text(stringResource(R.string.zones_title), style = MaterialTheme.typography.titleMedium)
        HeartZone.entries.reversed().forEach { zone ->
            Column(Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { Note(stringResource(R.string.zones_line, zone.number, zone.label, zone.fromPercent)) }
                    Text(Format.duration(zones[zone]), style = MaterialTheme.typography.titleSmall)
                }
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(zones[zone].toFloat() / zones.total).clip(CircleShape).background(colors.primary))
                }
            }
        }
    }
}
