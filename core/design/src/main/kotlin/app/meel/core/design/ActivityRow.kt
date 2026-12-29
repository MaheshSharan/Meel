package app.meel.core.design

import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units

/** One run or walk in a list. */
@Composable
fun ActivityRow(
    activity: Activity, units: Units, onOpen: () -> Unit, modifier: Modifier = Modifier,
    /** When it was, said as the list around it needs. */
    moment: String = Format.day(activity.date),
) {
    val colors = MaterialTheme.colorScheme
    val isRun = activity.type == ActivityType.RUN
    Column(modifier.fillMaxWidth().pressable(onClick = onOpen).padding(vertical = 16.dp).semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(painterResource(if (isRun) R.drawable.ic_sneaker else R.drawable.ic_person_simple_walk), stringResource(if (isRun) R.string.design_run else R.string.design_walk), Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(activity.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(moment, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(16.dp), colors.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Number("${Format.distance(activity.distanceM, units)} ${Format.distanceUnit(units)}", stringResource(R.string.design_distance), Modifier.weight(1f))
            Number(Format.duration(activity.movingMillis), stringResource(R.string.design_time), Modifier.weight(1f))
            Number("${Format.pace(activity.movingMillis, activity.distanceM, units)} ${Format.paceUnit(units)}", stringResource(R.string.design_pace), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Number(value: String, label: String, modifier: Modifier) = Column(modifier) {
    Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}
