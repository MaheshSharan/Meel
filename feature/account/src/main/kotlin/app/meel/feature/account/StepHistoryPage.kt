package app.meel.feature.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.feature.account.R as AccountR

@Composable
internal fun StepHistoryPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val result by model.stepsMessage.collectAsStateWithLifecycle()
    val isAllowed by model.readsHealthConnect.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { model.importSteps() }
    LaunchedEffect(Unit) { model.checkHealthConnect() }
    val hasPlayServices = hiltViewModel<BuildViewModel>().hasPlayServices
    Page(stringResource(AccountR.string.account_step_history), onBack = onBack) {
        Note(stringResource(if (hasPlayServices) AccountR.string.account_counters_play else AccountR.string.account_counters))
        MeelCard(Modifier.padding(top = 16.dp)) {
            CardTitle(stringResource(AccountR.string.account_health_connect))
            if (!model.hasHealthConnect) {
                Note(stringResource(AccountR.string.account_not_installed))
                return@MeelCard
            }
            Note(
                stringResource(if (isAllowed) AccountR.string.account_connected else AccountR.string.account_not_connected),
                Modifier.padding(bottom = 16.dp),
            )
            Problem(message)
            result?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall) }
            MeelButton(
                stringResource(if (isAllowed) AccountR.string.account_import_again else AccountR.string.account_connect_import), { if (isAllowed) model.importSteps() else ask.launch(model.healthPermissions) },
                icon = R.drawable.ic_heartbeat, isBusy = isBusy,
            )
        }
    }
}
