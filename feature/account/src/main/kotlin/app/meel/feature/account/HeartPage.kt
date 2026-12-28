package app.meel.feature.account

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SectionTitle
import app.meel.core.design.rememberPermission
import app.meel.core.model.Format
import app.meel.core.model.MAX_HEART_RANGE
import app.meel.core.sensors.HeartRateSensor
import app.meel.core.sensors.NearbySensor

/** Pairs a Bluetooth chest strap or a watch that shares its pulse. */
@Composable
internal fun HeartPage(onBack: () -> Unit, model: HeartViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val chosen by model.chosen.collectAsStateWithLifecycle()
    val pulse by model.pulse.collectAsStateWithLifecycle()
    val search by model.search.collectAsStateWithLifecycle()
    val me by model.profile.collectAsStateWithLifecycle()
    var isOn by remember { mutableStateOf(model.isOn) }
    val permission = rememberPermission(HeartRateSensor.permissions) { if (it && model.isOn) model.find() }
    LifecycleResumeEffect(Unit) {
        isOn = model.isOn
        onPauseOrDispose { }
    }
    Page("Heart rate sensor", onBack = onBack) {
        Note("Chest straps and watches that share their pulse over Bluetooth. Meel shows it live and keeps it with your run.")
        me?.let { MaxHeartCard(it.maxHeartRate) { bpm -> model.setMaxHeartRate(bpm) } }
        if (!model.exists) {
            Note("This phone has no Bluetooth for sensors.", Modifier.padding(top = 16.dp))
            return@Page
        }
        val mine = chosen
        if (mine != null) {
            Chosen(mine, pulse) { model.forget() }
        } else if (permission.isGranted && !isOn) {
            MeelButton("Turn on Bluetooth", { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, Modifier.padding(top = 20.dp), icon = R.drawable.ic_bluetooth)
        } else {
            Finder(search, { if (permission.isGranted) model.find() else permission.ask() }, model::choose)
        }
    }
}

/** Without a maximum there are no zones, so it is asked for here and never guessed. */
@Composable
private fun MaxHeartCard(saved: Int?, onSave: (Int?) -> Unit) {
    val field = rememberTextFieldState(saved?.toString().orEmpty())
    val text = field.text.toString().trim()
    val bpm = text.toIntOrNull()?.takeIf { it in MAX_HEART_RANGE }
    MeelCard(Modifier.padding(top = 16.dp)) {
        CardTitle("Heart rate zones", Modifier.padding(bottom = 12.dp))
        Field(
            field, "Maximum heart rate, bpm", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            hint = "220 minus your age is a rough guess. Leave empty for no zones.",
            error = "Between ${MAX_HEART_RANGE.first} and ${MAX_HEART_RANGE.last}".takeIf { text.isNotEmpty() && bpm == null },
        )
        MeelButton("Save", { onSave(bpm) }, Modifier.padding(top = 4.dp), ButtonKind.SECONDARY, isEnabled = (text.isEmpty() || bpm != null) && bpm != saved)
    }
}

@Composable
internal fun Chosen(sensor: NearbySensor, pulse: Int?, onForget: () -> Unit) {
    MeelCard(Modifier.padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sensor.name, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
                Metric(pulse?.toString() ?: Format.EMPTY, if (pulse == null) "Waiting for the sensor" else "Right now", unit = "bpm", style = MaterialTheme.typography.displaySmall)
            }
            Icon(painterResource(R.drawable.ic_heartbeat), null, Modifier.size(40.dp), if (pulse == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error)
        }
    }
    MeelButton("Forget this sensor", onForget, Modifier.padding(top = 12.dp), ButtonKind.SECONDARY, R.drawable.ic_trash)
}

@Composable
internal fun Finder(search: Search, onFind: () -> Unit, onChoose: (NearbySensor) -> Unit) {
    MeelButton("Find my sensor", onFind, Modifier.padding(top = 20.dp), icon = R.drawable.ic_bluetooth, isBusy = search.isRunning)
    search.message?.let { Box(Modifier.padding(top = 16.dp)) { Problem(it) } }
    if (search.found.isEmpty()) return
    SectionTitle("In reach")
    search.found.forEachIndexed { i, found ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ListRow(found.name, subtitle = "Tap to use it", icon = R.drawable.ic_heart, onClick = { onChoose(found) })
    }
}
