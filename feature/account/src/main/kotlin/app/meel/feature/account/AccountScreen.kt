package app.meel.feature.account

import app.meel.core.design.rememberSecretState
import app.meel.core.model.Format
import app.meel.core.model.Goals
import androidx.compose.foundation.text.input.clearText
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
import app.meel.core.model.MapSource
import app.meel.core.model.Profile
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
    val me = profile ?: return
    Page("Account") {
        ProfileCard(me)
        Settings(me, zones.size, updatesItself, onOpen)
        Group("Session") {
            // Logging out of an account that has no way back in would shut the person out.
            if (me.passwordHash != null || model.hasGoogle) ListRow("Log out", icon = R.drawable.ic_sign_out, onClick = { isLeaving = true })
            ListRow("Delete account", icon = R.drawable.ic_trash, color = MaterialTheme.colorScheme.error, onClick = { isDeleting = true })
        }
    }
    if (isLeaving) {
        ConfirmDialog("Log out?", "Your data stays on this phone. You need your password${if (model.hasGoogle) " or Google" else ""} to get back in.", "Log out", { model.logOut() }, { isLeaving = false }, isDanger = false)
    }
    if (isDeleting) {
        ConfirmDialog(
            "Delete everything?", "Your account, activities, steps and settings are erased from this phone and the app closes. This cannot be undone.",
            "Delete everything", model::deleteAccount, { isDeleting = false },
        )
    }
}

@Composable
private fun ProfileCard(me: Profile) = MeelCard {
    val since = Instant.ofEpochMilli(me.createdAtMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
            Text(me.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineMedium)
        }
        Column {
            Text(me.name, style = MaterialTheme.typography.headlineSmall)
            Note(me.email ?: "On this phone since $since")
        }
    }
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
    Group("Training") {
        Item("Goals and units", "${Format.count(me.stepGoal.toLong())} steps a day, ${Goals.weekly(me)} ${Format.distanceUnit(me.units)} a week", R.drawable.ic_target, AccountPage.GOALS)
        Item("Recording and display", "Voice coach ${onOff(me.hasVoice)}, auto-pause ${onOff(me.hasAutoPause)}", R.drawable.ic_gear, AccountPage.RECORDING)
        Item("Shoes", "Distance of each pair", R.drawable.ic_footprints, AccountPage.SHOES)
    }
    Group("Maps") {
        Item("Map", if (me.mapSource == MapSource.GOOGLE) "Google Maps" else "Open maps", R.drawable.ic_map_trifold, AccountPage.MAP)
        Item("Offline maps", "Streets without a signal", R.drawable.ic_download_simple, AccountPage.OFFLINE)
    }
    Group("Sensors and data") {
        Item("Heart rate sensor", me.heartSensorName ?: "None chosen", R.drawable.ic_heart, AccountPage.HEART)
        Item("Step history", "Health Connect", R.drawable.ic_heartbeat, AccountPage.STEPS)
    }
    Group("Privacy and security") {
        Item("Permissions", "What Meel may access", R.drawable.ic_shield_check, AccountPage.PERMISSIONS)
        Item("Password and app lock", "App lock ${onOff(me.hasAppLock)}", R.drawable.ic_lock, AccountPage.SECURITY)
        Item("Privacy zones", if (zones == 0) "None yet" else "$zones ${if (zones == 1) "zone" else "zones"}", R.drawable.ic_map_pin, AccountPage.ZONES)
        Item("Privacy and credits", "What stays here and what goes out", R.drawable.ic_eye, AccountPage.ABOUT)
    }
    Group("Your data") {
        Item("Backup and restore", "One encrypted file", R.drawable.ic_upload_simple, AccountPage.BACKUP)
    }
    if (updatesItself) {
        Group("App") {
            Item("Updates", "New versions and their notes", R.drawable.ic_export, AccountPage.UPDATES)
        }
    }
}

private fun onOff(isOn: Boolean) = if (isOn) "on" else "off"

@Composable
fun AccountPageScreen(page: AccountPage, onBack: () -> Unit, onOpen: (AccountPage) -> Unit, model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    val me = profile ?: return
    when (page) {
        AccountPage.GOALS -> Page("Goals and units", onBack = onBack) { GoalFields(me, model::update) }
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
        AccountPage.RESTORE -> RestorePage(model, "Restore a backup", onBack)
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
    Page("Map", onBack = onBack) {
        Choice(listOf(false to "Open maps", true to "Google Maps"), isGoogle, {
            isGoogle = it
            if (!it) model.update { me -> me.copy(mapSource = MapSource.OPEN) } else if (me.googleMapsKey != null) model.update { me -> me.copy(mapSource = MapSource.GOOGLE) }
        })
        if (!isGoogle) {
            Note("Free, no key needed. Pick streets, satellite or terrain with the layers button on any map. Village roads can be missing in some areas.", Modifier.padding(top = 16.dp))
            return@Page
        }
        Note("More detail and sharp satellite pictures. It needs your own key. Google gives 100,000 map tiles a month for free, which is plenty for one person.", Modifier.padding(top = 16.dp))
        SectionTitle("Get a key")
        Note(
            "1. Open Google Cloud and create a project with billing turned on.\n2. Turn on the Map Tiles API.\n3. Create an API key and limit it to the Map Tiles API.\n" +
                "4. Under Quotas, set a daily limit of 3,000 tiles, which keeps you inside the free amount.",
        )
        ListRow("Open Google Cloud", icon = R.drawable.ic_globe_hemisphere_west, onClick = {
            context.openScreen(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/tile.googleapis.com")))
        })
        Field(key, "Your API key", Modifier.padding(top = 8.dp), isPassword = true)
        message?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall) }
        MeelButton("Test and save key", { model.useGoogleMaps(key.text.toString().trim()) }, isEnabled = key.text.length > 20, isBusy = isBusy)
        if (me.googleMapsKey != null) {
            MeelButton(
                "Remove key", { model.update { it.copy(googleMapsKey = null, mapSource = MapSource.OPEN) }; key.clearText(); isGoogle = false },
                Modifier.padding(top = 12.dp), ButtonKind.SECONDARY, R.drawable.ic_trash,
            )
        }
        Note("The key is stored encrypted on this phone and goes only to Google.", Modifier.padding(top = 16.dp))
    }
}
