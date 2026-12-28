package app.meel.feature.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R

@Composable
internal fun StepHistoryPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val result by model.stepsMessage.collectAsStateWithLifecycle()
    val isAllowed by model.readsHealthConnect.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { model.importSteps() }
    LaunchedEffect(Unit) { model.checkHealthConnect() }
    val googlesLog = "Google's log".takeIf { hiltViewModel<BuildViewModel>().hasPlayServices }
    val counters = listOfNotNull("the step sensor", googlesLog).joinToString()
    Page("Step history", onBack = onBack) {
        Note("Meel uses every counter it can read on this phone and shows the highest number for each day: $counters and Health Connect.")
        MeelCard(Modifier.padding(top = 16.dp)) {
            CardTitle("Health Connect")
            if (!model.hasHealthConnect) {
                Note("Not installed on this phone.")
                return@MeelCard
            }
            Note(
                if (isAllowed) "Connected. New steps come in each time you open Meel."
                else "Not connected. Bring in the days other apps have saved, such as Google Fit or Samsung Health. They must share their steps with Health Connect first.",
                Modifier.padding(bottom = 16.dp),
            )
            Problem(message)
            result?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall) }
            MeelButton(
                if (isAllowed) "Import again" else "Connect and import", { if (isAllowed) model.importSteps() else ask.launch(model.healthPermissions) },
                icon = R.drawable.ic_heartbeat, isBusy = isBusy,
            )
        }
    }
}
