package app.meel.feature.account

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.ListRow
import app.meel.core.design.MeelCard
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SwitchRow
import app.meel.core.model.ThemeMode

@Composable
internal fun RecordingPage(model: AccountViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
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
            ListRow("Background battery use", subtitle = "If recordings stop early, let Meel run without limits here", icon = R.drawable.ic_lightning, onClick = { openBatterySettings(context) })
        }
    }
}

/** vivo and iQOO phones have their own switch. Everyone else gets Android's list. */
private fun openBatterySettings(context: Context) {
    val vivo = Intent().setComponent(ComponentName("com.iqoo.powersaving", "com.iqoo.powersaving.BackgroundHighUsageActivity"))
    try {
        context.startActivity(vivo)
    } catch (e: RuntimeException) { // not installed, or not open to other apps
        Log.i("Recording", "No vivo battery page: ${e.javaClass.simpleName}")
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}
