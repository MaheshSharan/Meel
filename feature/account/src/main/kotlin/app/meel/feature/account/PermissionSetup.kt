package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.AppPermission
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.SectionTitle
import app.meel.core.design.rememberPermission
import app.meel.core.design.rememberPermissionRequest

/** The last step of setup: everything Android has to ask, in one place. All of it can be skipped. */
@Composable
internal fun PermissionSetup(model: AccountViewModel, onDone: () -> Unit) {
    val states = AppPermission.asked.map { it to rememberPermission(it.names) }
    val missing = states.filterNot { (_, state) -> state.isGranted }.flatMap { (permission, _) -> permission.names }
    val allowAll = rememberPermissionRequest(missing)
    val message by model.message.collectAsStateWithLifecycle()
    Page(stringResource(R.string.account_set_up_permissions), bottom = {
        if (missing.isEmpty()) {
            MeelButton(stringResource(R.string.account_start_using), onDone)
        } else {
            MeelButton(stringResource(R.string.account_allow_all), allowAll)
            TextButton(onDone, Modifier.padding(bottom = 4.dp)) { Text(stringResource(R.string.account_not_now), style = MaterialTheme.typography.titleSmall) }
        }
    }) {
        Note(stringResource(R.string.account_step_two))
        states.forEach { (permission, state) -> PermissionRow(permission, state) }
        SectionTitle(stringResource(R.string.account_optional))
        HealthConnectRow(model)
        Problem(message)
        BatteryRow()
    }
}
