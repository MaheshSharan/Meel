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
import androidx.compose.ui.res.stringResource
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
import app.meel.feature.account.R as AccountR

@Composable
internal fun ZonesPage(model: AccountViewModel, onBack: () -> Unit) {
    val zones by model.zones.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf<PrivacyZone?>(null) }
    Page(stringResource(AccountR.string.account_privacy_zones), onBack = onBack) {
        Note(stringResource(AccountR.string.account_zones_text))
        if (zones.isEmpty()) EmptyState(PandaPose.SLEEP, stringResource(AccountR.string.account_no_zones), stringResource(AccountR.string.account_no_zones_text))
        zones.forEach { zone ->
            ListRow(zone.name, subtitle = stringResource(AccountR.string.account_around_it, zone.radiusM), icon = R.drawable.ic_map_pin) {
                RoundIcon(R.drawable.ic_trash, stringResource(AccountR.string.account_delete_named, zone.name), { leaving = zone })
            }
        }
        AddZone(model)
    }
    leaving?.let { zone ->
        ConfirmDialog(
            stringResource(AccountR.string.account_delete_question, zone.name), stringResource(AccountR.string.account_delete_zone_text), stringResource(AccountR.string.account_delete),
            { model.deleteZone(zone.id) }, { leaving = null },
        )
    }
}

@Composable
private fun AddZone(model: AccountViewModel) = MeelCard(Modifier.padding(top = 16.dp)) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val name = rememberTextFieldState(stringResource(AccountR.string.account_home))
    var radius by rememberSaveable { mutableIntStateOf(200) }
    val unnamed = stringResource(AccountR.string.account_zone)
    val add = { model.addZoneHere(name.text.toString().trim().ifEmpty { unnamed }.take(40), radius) {} }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { if (it) add() }
    CardTitle(stringResource(AccountR.string.account_add_here), Modifier.padding(bottom = 12.dp))
    Field(name, stringResource(AccountR.string.account_name), keyboard = KeyboardOptions(KeyboardCapitalization.Words), placeholder = stringResource(AccountR.string.account_place_example))
    Choice(listOf(100, 200, 400).map { it to stringResource(AccountR.string.account_metres, it) }, radius, { radius = it }, Modifier.padding(bottom = 16.dp))
    Problem(message)
    MeelButton(stringResource(AccountR.string.account_add_zone), { if (location.isGranted) add() else location.ask() }, icon = R.drawable.ic_plus, isBusy = isBusy)
}
