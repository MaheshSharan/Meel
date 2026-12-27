package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    Page("Recording and display", onBack = onBack) {
        MeelCard {
            CardTitle("Display")
            Choice(
                listOf(ThemeMode.SYSTEM to "Automatic", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), me.theme,
                { mode -> model.update { it.copy(theme = mode) } }, Modifier.padding(vertical = 8.dp),
            )
            SwitchRow("Keep screen on", "While the live screen is open", me.keepsScreenOn) { on -> model.update { it.copy(keepsScreenOn = on) } }
        }
        MeelCard(Modifier.padding(top = 14.dp)) {
            CardTitle("Recording")
            SwitchRow("Voice coach", "Speaks time and pace at every kilometre or mile", me.hasVoice) { on -> model.update { it.copy(hasVoice = on) } }
            SwitchRow("Automatic laps", "Adds a lap at every kilometre or mile", me.hasAutoLap) { on -> model.update { it.copy(hasAutoLap = on) } }
            SwitchRow("Auto-pause", "Stops the clock when you stand still", me.hasAutoPause) { on -> model.update { it.copy(hasAutoPause = on) } }
            BatteryRow()
        }
    }
}
