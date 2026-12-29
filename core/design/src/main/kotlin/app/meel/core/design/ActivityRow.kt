package app.meel.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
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
    Row(
        modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 14.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainer), Alignment.Center) {
            Icon(painterResource(if (isRun) R.drawable.ic_person_simple_run else R.drawable.ic_person_simple_walk), stringResource(if (isRun) R.string.design_run else R.string.design_walk), Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(activity.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Note("$moment · ${Format.duration(activity.movingMillis)}")
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${Format.distance(activity.distanceM, units)} ${Format.distanceUnit(units)}", style = MaterialTheme.typography.titleMedium)
            Note("${Format.pace(activity.movingMillis, activity.distanceM, units)} ${Format.paceUnit(units)}")
        }
    }
}
