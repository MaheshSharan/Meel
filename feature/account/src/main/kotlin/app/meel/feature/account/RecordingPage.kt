package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.MeelCard
import app.meel.core.design.Page
import app.meel.core.design.SwitchRow
import app.meel.core.model.ThemeMode

@Composable
internal fun RecordingPage(model: AccountViewModel, onBack: () -> Unit) {
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    Page(stringResource(R.string.account_recording), onBack = onBack) {
        MeelCard {
            CardTitle(stringResource(R.string.account_display))
            Choice(
                listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.account_automatic), ThemeMode.LIGHT to stringResource(R.string.account_light),
                    ThemeMode.DARK to stringResource(R.string.account_dark),
                ), me.theme,
                { mode -> model.update { it.copy(theme = mode) } }, Modifier.padding(vertical = 8.dp),
            )
            SwitchRow(stringResource(R.string.account_keep_screen_on), stringResource(R.string.account_keep_screen_text), me.keepsScreenOn) { on -> model.update { it.copy(keepsScreenOn = on) } }
        }
        MeelCard(Modifier.padding(top = 14.dp)) {
            CardTitle(stringResource(R.string.account_recording_card))
            SwitchRow(stringResource(R.string.account_voice_coach), stringResource(R.string.account_voice_text), me.hasVoice) { on -> model.update { it.copy(hasVoice = on) } }
            SwitchRow(stringResource(R.string.account_auto_laps), stringResource(R.string.account_auto_laps_text), me.hasAutoLap) { on -> model.update { it.copy(hasAutoLap = on) } }
            SwitchRow(stringResource(R.string.account_auto_pause), stringResource(R.string.account_auto_pause_text), me.hasAutoPause) { on -> model.update { it.copy(hasAutoPause = on) } }
            BatteryRow()
        }
    }
}
