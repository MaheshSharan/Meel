package app.meel.feature.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.ActivityRow
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.card
import app.meel.core.model.Activity
import app.meel.core.model.Units
import app.meel.feature.today.R as TodayR

@Composable
internal fun LatestCard(activity: Activity?, units: Units, onOpen: (Long) -> Unit, onLog: () -> Unit) {
    if (activity == null) {
        MeelCard {
            CardTitle(stringResource(TodayR.string.today_latest_activity))
            Note(stringResource(TodayR.string.today_latest_empty), Modifier.padding(top = 4.dp))
        }
        return
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(TodayR.string.today_latest_activity), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            TextButton(onLog) {
                Text(stringResource(TodayR.string.today_view_all), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.ic_arrow_right), null, Modifier.padding(start = 6.dp).size(16.dp), MaterialTheme.colorScheme.secondary)
            }
        }
        ActivityRow(activity, units, { onOpen(activity.id) }, Modifier.card().padding(horizontal = 14.dp))
    }
}
