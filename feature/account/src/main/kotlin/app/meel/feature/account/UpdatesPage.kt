package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SwitchRow
import app.meel.core.sensors.RecordingService
import app.meel.core.update.AppUpdater
import app.meel.core.update.CheckResult
import app.meel.feature.account.R as AccountR
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

@HiltViewModel
internal class UpdatesViewModel @Inject constructor(updater: Optional<AppUpdater>) : ViewModel() {
    val updater = updater.getOrNull()
}

/** The installed version, and looking for a newer one. The offer itself is shown over the app. */
@Composable
internal fun UpdatesPage(onBack: () -> Unit, model: UpdatesViewModel = hiltViewModel()) {
    // Account only leads here in a build that updates itself.
    val updater = model.updater ?: return
    val state by updater.state.collectAsStateWithLifecycle()
    val live by RecordingService.state.collectAsStateWithLifecycle()
    val release = state.release
    Page(stringResource(AccountR.string.account_updates), onBack = onBack) {
        MeelCard {
            CardTitle(stringResource(AccountR.string.account_version, updater.installedVersion.toString()))
            SwitchRow(stringResource(AccountR.string.account_check_automatically), stringResource(AccountR.string.account_when_opened), state.isAutomatic, updater::setAutomatic)
        }
        val message = when {
            release != null && live != null -> stringResource(AccountR.string.account_ready_finish, release.version.toString())
            release != null -> stringResource(AccountR.string.account_ready, release.version.toString())
            state.check == CheckResult.UP_TO_DATE -> stringResource(AccountR.string.account_newest)
            state.check == CheckResult.FAILED -> stringResource(AccountR.string.account_check_failed)
            else -> null
        }
        message?.let { Text(it, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall) }
        MeelButton(
            stringResource(if (release == null) AccountR.string.account_check_updates else AccountR.string.account_see_new), { if (release == null) updater.check() else updater.offer() },
            Modifier.padding(top = 16.dp), icon = R.drawable.ic_export, isEnabled = release == null || live == null,
            isBusy = state.check == CheckResult.CHECKING,
        )
        Note(stringResource(AccountR.string.account_updates_keep), Modifier.padding(top = 16.dp))
    }
}
