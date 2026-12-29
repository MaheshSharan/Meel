package app.meel.feature.account

import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import app.meel.core.design.pressable
import app.meel.core.design.AvatarPicker
import app.meel.core.design.Avatar
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SectionTitle
import app.meel.core.design.rememberSecretState
import app.meel.core.model.Format
import app.meel.core.model.Goals
import app.meel.core.model.MapSource
import app.meel.core.model.Profile
import app.meel.feature.account.R as AccountR
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class AccountPage { GOALS, RECORDING, SHOES, MAP, OFFLINE, HEART, STEPS, PERMISSIONS, SECURITY, CODES, LINK_GOOGLE, ZONES, BACKUP, RESTORE, UPDATES, ABOUT, LICENSES }

@Composable
fun AccountScreen(onOpen: (AccountPage) -> Unit, model: AccountViewModel = hiltViewModel()) {
    val updatesItself = hiltViewModel<BuildViewModel>().updatesItself
    val profile by model.profile.collectAsStateWithLifecycle()
    val zones by model.zones.collectAsStateWithLifecycle()
    var isLeaving by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    val me = profile ?: return
    Page(stringResource(AccountR.string.account_title)) {
        ProfileCard(me) { isChoosing = true }
        Settings(me, zones.size, updatesItself, onOpen)
        Group(stringResource(AccountR.string.account_session)) {
            // Logging out of an account that has no way back in would shut the person out.
            if (me.passwordHash != null || model.hasGoogle) ListRow(stringResource(AccountR.string.account_log_out), icon = R.drawable.ic_sign_out, onClick = { isLeaving = true })
            ListRow(stringResource(AccountR.string.account_delete_account), icon = R.drawable.ic_trash, color = MaterialTheme.colorScheme.error, onClick = { isDeleting = true })
        }
    }
    if (isChoosing) {
        PictureDialog(me.avatar, { chosen -> model.update { it.copy(avatar = chosen) } }, { isChoosing = false })
    }
    if (isLeaving) {
        ConfirmDialog(stringResource(AccountR.string.account_log_out_title), stringResource(if (model.hasGoogle) AccountR.string.account_log_out_text_google else AccountR.string.account_log_out_text), stringResource(AccountR.string.account_log_out), { model.logOut() }, { isLeaving = false }, isDanger = false)
    }
    if (isDeleting) {
        ConfirmDialog(
            stringResource(AccountR.string.account_delete_title), stringResource(AccountR.string.account_delete_text),
            stringResource(AccountR.string.account_delete_everything), model::deleteAccount, { isDeleting = false },
        )
    }
}

@Composable
private fun ProfileCard(me: Profile, onPicture: () -> Unit) = MeelCard(Modifier.pressable(onClick = onPicture)) {
    val since = Instant.ofEpochMilli(me.createdAtMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Avatar(me.avatar, me.name, 64.dp)
        Column(Modifier.weight(1f)) {
            Text(me.name, style = MaterialTheme.typography.headlineSmall)
            Note(me.email ?: stringResource(AccountR.string.account_on_phone_since, since))
        }
        Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The picture changes only on Save. */
@Composable
private fun PictureDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onDismiss(); onSave(chosen) }) { Text(stringResource(AccountR.string.account_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(AccountR.string.account_cancel)) } },
        title = { Text(stringResource(AccountR.string.account_pick_picture), style = MaterialTheme.typography.titleLarge) },
        text = { AvatarPicker(chosen, { chosen = it }, Modifier.verticalScroll(rememberScrollState())) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun Group(title: String, rows: @Composable ColumnScope.() -> Unit) = MeelCard(Modifier.padding(top = 14.dp)) {
    CardTitle(title)
    rows()
}

@Composable
private fun Settings(me: Profile, zones: Int, updatesItself: Boolean, onOpen: (AccountPage) -> Unit) {
    @Composable
    fun Item(title: String, value: String, icon: Int, page: AccountPage) = ListRow(title, subtitle = value, icon = icon, onClick = { onOpen(page) })
    Group(stringResource(AccountR.string.account_training)) {
        Item(
            stringResource(AccountR.string.account_goals_and_units),
            stringResource(AccountR.string.account_goals_summary, Format.count(me.stepGoal.toLong()), Goals.weekly(me).toString(), Format.distanceUnit(me.units)),
            R.drawable.ic_target, AccountPage.GOALS)
        Item(stringResource(AccountR.string.account_recording), stringResource(AccountR.string.account_recording_summary, onOff(me.hasVoice), onOff(me.hasAutoPause)), R.drawable.ic_gear, AccountPage.RECORDING)
        Item(stringResource(AccountR.string.account_shoes), stringResource(AccountR.string.account_shoes_summary), R.drawable.ic_footprints, AccountPage.SHOES)
    }
    Group(stringResource(AccountR.string.account_maps)) {
        Item(stringResource(AccountR.string.account_map), stringResource(if (me.mapSource == MapSource.GOOGLE) AccountR.string.account_google_maps else AccountR.string.account_open_maps), R.drawable.ic_map_trifold, AccountPage.MAP)
        Item(stringResource(AccountR.string.account_offline_maps), stringResource(AccountR.string.account_offline_summary), R.drawable.ic_download_simple, AccountPage.OFFLINE)
    }
    Group(stringResource(AccountR.string.account_sensors)) {
        Item(stringResource(AccountR.string.account_heart_sensor), me.heartSensorName ?: stringResource(AccountR.string.account_none_chosen), R.drawable.ic_heart, AccountPage.HEART)
        Item(stringResource(AccountR.string.account_step_history), stringResource(AccountR.string.account_health_connect), R.drawable.ic_heartbeat, AccountPage.STEPS)
    }
    Group(stringResource(AccountR.string.account_privacy_security)) {
        Item(stringResource(AccountR.string.account_permissions), stringResource(AccountR.string.account_permissions_summary), R.drawable.ic_shield_check, AccountPage.PERMISSIONS)
        Item(stringResource(AccountR.string.account_password_lock), stringResource(AccountR.string.account_app_lock_summary, onOff(me.hasAppLock)), R.drawable.ic_lock, AccountPage.SECURITY)
        Item(stringResource(AccountR.string.account_privacy_zones), if (zones == 0) stringResource(AccountR.string.account_none_yet) else pluralStringResource(AccountR.plurals.account_zone_count, zones, zones), R.drawable.ic_map_pin, AccountPage.ZONES)
        Item(stringResource(AccountR.string.account_privacy_credits), stringResource(AccountR.string.account_privacy_summary), R.drawable.ic_eye, AccountPage.ABOUT)
    }
    Group(stringResource(AccountR.string.account_your_data)) {
        Item(stringResource(AccountR.string.account_backup_restore), stringResource(AccountR.string.account_backup_summary), R.drawable.ic_upload_simple, AccountPage.BACKUP)
    }
    if (updatesItself) {
        Group(stringResource(AccountR.string.account_app)) {
            Item(stringResource(AccountR.string.account_updates), stringResource(AccountR.string.account_updates_summary), R.drawable.ic_export, AccountPage.UPDATES)
        }
    }
}

@Composable
private fun onOff(isOn: Boolean) = stringResource(if (isOn) AccountR.string.account_on else AccountR.string.account_off)

@Composable
fun AccountPageScreen(page: AccountPage, onBack: () -> Unit, onOpen: (AccountPage) -> Unit, model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    val me = profile ?: return
    when (page) {
        AccountPage.GOALS -> Page(stringResource(AccountR.string.account_goals_and_units), onBack = onBack) { GoalFields(me, model::update) }
        AccountPage.RECORDING -> RecordingPage(model, onBack)
        AccountPage.SHOES -> ShoesPage(onBack)
        AccountPage.MAP -> MapPage(model, onBack)
        AccountPage.OFFLINE -> OfflinePage(onBack)
        AccountPage.HEART -> HeartPage(onBack)
        AccountPage.STEPS -> StepHistoryPage(model, onBack)
        AccountPage.PERMISSIONS -> PermissionsPage(model, onBack, onOpen)
        AccountPage.SECURITY -> SecurityPage(model, onBack, onOpen)
        AccountPage.CODES -> NewCodesPage(model, onBack)
        AccountPage.LINK_GOOGLE -> LinkGooglePage(model, onBack)
        AccountPage.ZONES -> ZonesPage(model, onBack)
        AccountPage.BACKUP -> BackupPage(model, onBack) { onOpen(AccountPage.RESTORE) }
        AccountPage.RESTORE -> RestorePage(model, stringResource(AccountR.string.account_restore_title), onBack)
        AccountPage.UPDATES -> UpdatesPage(onBack)
        AccountPage.ABOUT -> PrivacyPage(onBack) { onOpen(AccountPage.LICENSES) }
        AccountPage.LICENSES -> LicensesPage(onBack)
    }
}

@Composable
private fun MapPage(model: AccountViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val key = rememberSecretState(me.googleMapsKey.orEmpty())
    var isGoogle by rememberSaveable { mutableStateOf(me.mapSource == MapSource.GOOGLE) }
    Page(stringResource(AccountR.string.account_map), onBack = onBack) {
        Choice(listOf(false to stringResource(AccountR.string.account_open_maps), true to stringResource(AccountR.string.account_google_maps)), isGoogle, {
            isGoogle = it
            if (!it) model.update { me -> me.copy(mapSource = MapSource.OPEN) } else if (me.googleMapsKey != null) model.update { me -> me.copy(mapSource = MapSource.GOOGLE) }
        })
        if (!isGoogle) {
            Note(stringResource(AccountR.string.account_open_maps_text), Modifier.padding(top = 16.dp))
            return@Page
        }
        Note(stringResource(AccountR.string.account_google_maps_text), Modifier.padding(top = 16.dp))
        SectionTitle(stringResource(AccountR.string.account_get_key))
        Note(stringResource(AccountR.string.account_key_steps))
        ListRow(stringResource(AccountR.string.account_open_cloud), icon = R.drawable.ic_globe_hemisphere_west, onClick = {
            context.openScreen(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/tile.googleapis.com")))
        })
        Field(key, stringResource(AccountR.string.account_api_key), Modifier.padding(top = 8.dp), isPassword = true, placeholder = stringResource(AccountR.string.account_key_paste))
        message?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall) }
        MeelButton(stringResource(AccountR.string.account_test_key), { model.useGoogleMaps(key.text.toString().trim()) }, isEnabled = key.text.length > 20, isBusy = isBusy)
        if (me.googleMapsKey != null) {
            MeelButton(
                stringResource(AccountR.string.account_remove_key), { model.update { it.copy(googleMapsKey = null, mapSource = MapSource.OPEN) }; key.clearText(); isGoogle = false },
                Modifier.padding(top = 12.dp), ButtonKind.SECONDARY, R.drawable.ic_trash,
            )
        }
        Note(stringResource(AccountR.string.account_key_stored), Modifier.padding(top = 16.dp))
    }
}
