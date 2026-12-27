package app.meel.feature.account

import android.Manifest
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.EmptyState
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.rememberPermission
import app.meel.core.model.PrivacyZone

@Composable
internal fun ZonesPage(model: AccountViewModel, onBack: () -> Unit) {
    val zones by model.zones.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf<PrivacyZone?>(null) }
    Page("Privacy zones", onBack = onBack) {
        Note("Routes inside a zone are cut from shared pictures and exported files. Your own map still shows them.")
        if (zones.isEmpty()) EmptyState(PandaPose.SLEEP, "No zones yet", "Stand at home and add one, so nobody sees where you start.")
        zones.forEach { zone ->
            ListRow(zone.name, subtitle = "${zone.radiusM} m around it", icon = R.drawable.ic_map_pin) {
                RoundIcon(R.drawable.ic_trash, "Delete ${zone.name}", { leaving = zone })
            }
        }
        AddZone(model)
    }
    leaving?.let { zone ->
        ConfirmDialog(
            "Delete ${zone.name}?", "Routes there will show again in shared pictures and exported files.", "Delete",
            { model.deleteZone(zone.id) }, { leaving = null },
        )
    }
}

@Composable
private fun AddZone(model: AccountViewModel) = MeelCard(Modifier.padding(top = 16.dp)) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val name = rememberTextFieldState("Home")
    var radius by rememberSaveable { mutableIntStateOf(200) }
    val add = { model.addZoneHere(name.text.toString().trim().ifEmpty { "Zone" }.take(40), radius) {} }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { if (it) add() }
    CardTitle("Add where you are now", Modifier.padding(bottom = 12.dp))
    Field(name, "Name", keyboard = KeyboardOptions(KeyboardCapitalization.Words))
    Choice(listOf(100 to "100 m", 200 to "200 m", 400 to "400 m"), radius, { radius = it }, Modifier.padding(bottom = 16.dp))
    Problem(message)
    MeelButton("Add zone", { if (location.isGranted) add() else location.ask() }, icon = R.drawable.ic_plus, isBusy = isBusy)
}
