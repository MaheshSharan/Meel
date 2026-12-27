package app.meel.feature.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.sensors.HealthConnect

@Composable
internal fun StepHistoryPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val done by model.done.collectAsStateWithLifecycle()
    val isAllowed by model.readsHealthConnect.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { model.importSteps() }
    LaunchedEffect(Unit) { model.checkHealthConnect() }
    Page("Step history", onBack = onBack) {
        Note("Meel uses every counter it can read on this phone and shows the highest number for each day: the step sensor, Google's log and Health Connect.")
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
            Done(done)
            MeelButton(
                if (isAllowed) "Import again" else "Connect and import", { if (isAllowed) model.importSteps() else ask.launch(HealthConnect.permissions) },
                icon = R.drawable.ic_heartbeat, isBusy = isBusy,
            )
        }
    }
}
