package app.meel.feature.account

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.EmptyState
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.SectionTitle
import app.meel.core.design.SwitchRow
import app.meel.core.design.rememberPermission
import app.meel.core.model.MapSource
import app.meel.core.model.ThemeMode
import app.meel.core.sensors.HealthConnect
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class AccountPage { GOALS, RECORDING, MAP, OFFLINE, HEART, STEPS, SECURITY, CODES, ZONES, BACKUP, RESTORE, ABOUT }

@Composable
fun AccountScreen(onOpen: (AccountPage) -> Unit, model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    var isDeleting by remember { mutableStateOf(false) }
    val me = profile ?: return
    val since = Instant.ofEpochMilli(me.createdAtMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    val line = @Composable { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
    Page("Account") {
        Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                Text(me.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineMedium)
            }
            Column {
                Text(me.name, style = MaterialTheme.typography.headlineSmall)
                Note(me.email ?: "On this phone since $since")
            }
        }
        PandaBanner("Keep a backup", "One encrypted file, in case you lose this phone.", PandaPose.WAVE) { onOpen(AccountPage.BACKUP) }
        SectionTitle("Settings")
        ListRow("Goals and units", icon = R.drawable.ic_target, onClick = { onOpen(AccountPage.GOALS) })
        line()
        ListRow("Recording and display", icon = R.drawable.ic_gear, onClick = { onOpen(AccountPage.RECORDING) })
        line()
        ListRow("Map", icon = R.drawable.ic_map_trifold, onClick = { onOpen(AccountPage.MAP) })
        line()
        ListRow("Offline maps", icon = R.drawable.ic_download_simple, onClick = { onOpen(AccountPage.OFFLINE) })
        line()
        ListRow("Heart rate sensor", icon = R.drawable.ic_heart, onClick = { onOpen(AccountPage.HEART) })
        line()
        ListRow("Step history and Health Connect", icon = R.drawable.ic_heartbeat, onClick = { onOpen(AccountPage.STEPS) })
        line()
        ListRow("Password and app lock", icon = R.drawable.ic_lock, onClick = { onOpen(AccountPage.SECURITY) })
        line()
        ListRow("Privacy zones", icon = R.drawable.ic_shield_check, onClick = { onOpen(AccountPage.ZONES) })
        line()
        ListRow("Backup and restore", icon = R.drawable.ic_upload_simple, onClick = { onOpen(AccountPage.BACKUP) })
        line()
        ListRow("Privacy and credits", icon = R.drawable.ic_eye, onClick = { onOpen(AccountPage.ABOUT) })
        line()
        ListRow("Log out", icon = R.drawable.ic_sign_out, onClick = { model.logOut() })
        line()
        ListRow("Delete account", icon = R.drawable.ic_trash, color = MaterialTheme.colorScheme.error, onClick = { isDeleting = true })
    }
    if (isDeleting) {
        ConfirmDialog(
            "Delete everything?", "Your account, activities, steps and settings are erased from this phone and the app closes. This cannot be undone.",
            "Delete everything", model::deleteAccount, { isDeleting = false },
        )
    }
}

@Composable
fun AccountPageScreen(page: AccountPage, onBack: () -> Unit, onOpen: (AccountPage) -> Unit, model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    val me = profile ?: return
    when (page) {
        AccountPage.GOALS -> Page("Goals and units", onBack = onBack) { GoalFields(me, model::update) }
        AccountPage.RECORDING -> RecordingPage(model, onBack)
        AccountPage.MAP -> MapPage(model, onBack)
        AccountPage.OFFLINE -> OfflinePage(onBack)
        AccountPage.HEART -> HeartPage(onBack)
        AccountPage.STEPS -> StepsPage(model, onBack)
        AccountPage.SECURITY -> SecurityPage(model, onBack, onOpen)
        AccountPage.CODES -> NewCodesPage(model, onBack)
        AccountPage.ZONES -> ZonesPage(model, onBack)
        AccountPage.BACKUP -> BackupPage(model, onBack) { onOpen(AccountPage.RESTORE) }
        AccountPage.RESTORE -> RestorePage(model, "Restore a backup", onBack)
        AccountPage.ABOUT -> AboutPage(onBack)
    }
}

@Composable
private fun RecordingPage(model: AccountViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    Page("Recording and display", onBack = onBack) {
        Text("Theme", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
        Choice(
            listOf(ThemeMode.SYSTEM to "Automatic", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), me.theme,
            { mode -> model.update { it.copy(theme = mode) } }, Modifier.padding(bottom = 16.dp),
        )
        SwitchRow("Voice coach", "Speaks time and pace at every kilometre or mile", me.hasVoice) { on -> model.update { it.copy(hasVoice = on) } }
        SwitchRow("Automatic laps", "Adds a lap at every kilometre or mile. The lap button works either way.", me.hasAutoLap) { on -> model.update { it.copy(hasAutoLap = on) } }
        SwitchRow("Auto-pause", "Stops the clock when you stand still", me.hasAutoPause) { on -> model.update { it.copy(hasAutoPause = on) } }
        SwitchRow("Keep screen on", "While the live screen is open", me.keepsScreenOn) { on -> model.update { it.copy(keepsScreenOn = on) } }
        ListRow("Background battery use", subtitle = "If recordings stop early, let Meel run without limits here", icon = R.drawable.ic_lightning, onClick = { openBatterySettings(context) })
    }
}

/** vivo and iQOO phones have their own switch. Everyone else gets Android's list. */
private fun openBatterySettings(context: Context) {
    val vivo = Intent().setComponent(ComponentName("com.iqoo.powersaving", "com.iqoo.powersaving.BackgroundHighUsageActivity"))
    try {
        context.startActivity(vivo)
    } catch (_: RuntimeException) { // not installed, or not open to other apps
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

@Composable
private fun MapPage(model: AccountViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val key = rememberTextFieldState(me.googleMapsKey.orEmpty())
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
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/tile.googleapis.com")))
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

@Composable
private fun StepsPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val isAllowed by model.readsHealthConnect.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { model.importSteps() }
    LaunchedEffect(Unit) { model.checkHealthConnect() }
    Page("Step history", onBack = onBack) {
        Note("Meel uses every counter it can read on this phone and shows the highest number for each day: the step sensor, Google's log and Health Connect.")
        SectionTitle("Health Connect")
        if (!model.hasHealthConnect) {
            Note("Health Connect is not installed on this phone.")
            return@Page
        }
        Note(
            if (isAllowed) "Connected. New steps come in each time you open Meel."
            else "Bring in the days other apps have saved, such as Google Fit, Samsung Health or your phone's health app. They must share their steps with Health Connect first.",
        )
        message?.let { Text(it, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall) }
        MeelButton(
            if (isAllowed) "Import again" else "Connect and import", { if (isAllowed) model.importSteps() else ask.launch(HealthConnect.permissions) },
            Modifier.padding(top = 20.dp), icon = R.drawable.ic_heartbeat, isBusy = isBusy,
        )
    }
}

@Composable
private fun SecurityPage(model: AccountViewModel, onBack: () -> Unit, onOpen: (AccountPage) -> Unit) {
    val activity = LocalActivity.current ?: return
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val old = rememberTextFieldState()
    val new = rememberTextFieldState()
    val hasPassword = me.passwordHash != null
    Page("Password and app lock", onBack = onBack) {
        if (hasPassword || activity.hasFingerprint()) {
            SwitchRow("App lock", "Ask for fingerprint or password when Meel opens", me.hasAppLock) { on -> model.update { it.copy(hasAppLock = on) } }
        }
        if (hasPassword) ListRow("New recovery codes", subtitle = "The old ones stop working", icon = R.drawable.ic_key, onClick = { onOpen(AccountPage.CODES) })
        if (hasGoogle && me.email == null) {
            ListRow("Link Google", subtitle = "A second way in if you forget your password", icon = R.drawable.ic_google_logo, onClick = { model.linkGoogle(activity) })
        }
        SectionTitle(if (hasPassword) "Change password" else "Set a password")
        if (hasPassword) Field(old, "Current password", isPassword = true)
        Field(new, "New password", hint = "At least $SHORTEST_PASSWORD characters", isPassword = true)
        Problem(message)
        MeelButton(
            "Save password", { model.changePassword(old.text.toString(), new.text.toString(), onBack) },
            isEnabled = new.text.length >= SHORTEST_PASSWORD && (!hasPassword || old.text.isNotEmpty()), isBusy = isBusy,
        )
    }
}

/** Behind the password, because new codes can reset it. */
@Composable
private fun NewCodesPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberTextFieldState()
    Page("New recovery codes", onBack = onBack) {
        Note("You get ten new codes. The old ones stop working.", Modifier.padding(bottom = 20.dp))
        Field(password, "Current password", isPassword = true)
        Problem(message)
        MeelButton("Make new codes", { model.renewCodes(password.text.toString()) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
    }
}

@Composable
private fun ZonesPage(model: AccountViewModel, onBack: () -> Unit) {
    val zones by model.zones.collectAsStateWithLifecycle()
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val name = rememberTextFieldState("Home")
    var radius by rememberSaveable { mutableStateOf(200) }
    val add = { model.addZoneHere(name.text.toString().trim().ifEmpty { "Zone" }.take(40), radius) {} }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { if (it) add() }
    Page("Privacy zones", onBack = onBack) {
        Note("Routes inside a zone are cut from shared pictures and exported files. Your own map still shows them.")
        if (zones.isEmpty()) EmptyState(PandaPose.SLEEP, "No zones yet", "Stand at home and add one, so nobody sees where you start.")
        zones.forEach { zone ->
            ListRow(zone.name, subtitle = "${zone.radiusM} m around it", icon = R.drawable.ic_map_pin) {
                RoundIcon(R.drawable.ic_trash, "Delete ${zone.name}", { model.deleteZone(zone.id) })
            }
        }
        SectionTitle("Add where you are now")
        Field(name, "Name", keyboard = KeyboardOptions(KeyboardCapitalization.Words))
        Choice(listOf(100 to "100 m", 200 to "200 m", 400 to "400 m"), radius, { radius = it }, Modifier.padding(bottom = 16.dp))
        Problem(message)
        MeelButton("Add zone", { if (location.isGranted) add() else location.ask() }, icon = R.drawable.ic_plus, isBusy = isBusy)
    }
}

@Composable
private fun BackupPage(model: AccountViewModel, onBack: () -> Unit, onRestore: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberTextFieldState()
    val repeated = rememberTextFieldState()
    val isSame = password.text.toString() == repeated.text.toString()
    val target = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { if (it != null) model.backUp(it, password.text.toString()) }
    Page("Backup and restore", onBack = onBack) {
        Note("One file with your account, activities, routes and steps. It is encrypted with the password you set here. Without that password nobody can open it, not even you.")
        Field(password, "Backup password", Modifier.padding(top = 20.dp), hint = "At least $SHORTEST_PASSWORD characters. Write it down.", isPassword = true)
        // A typo here would make a backup that nobody can open.
        Field(repeated, "Repeat password", error = "The passwords differ".takeIf { repeated.text.isNotEmpty() && !isSame }, isPassword = true)
        message?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall) }
        MeelButton("Save backup", { target.launch("meel-${LocalDate.now()}.meel") }, icon = R.drawable.ic_download_simple, isEnabled = password.text.length >= SHORTEST_PASSWORD && isSame, isBusy = isBusy)
        MeelButton("Restore from a file", onRestore, Modifier.padding(top = 12.dp), ButtonKind.SECONDARY, R.drawable.ic_upload_simple, isEnabled = !isBusy)
    }
}

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Page("Privacy and credits", onBack = onBack) {
        Note("Meel $version")
        SectionTitle("What stays here")
        Note("Everything. Your account, routes, steps and settings are in an encrypted database on this phone. Meel has no server, no ads and no tracking.")
        SectionTitle("What goes out")
        Note("Map pictures come from OpenFreeMap, satellite pictures from EOX and ground heights from Mapterhorn. Their servers can see which area you look at and your internet address, never your name or your activities. Steps while Meel is closed are counted by Google Play services on this phone.\n\nIf you turn on Google Maps, maps come from Google, which then sees your key and the area you look at. Offline areas and ground heights still come from the services above.")
        SectionTitle("Health data")
        Note("A heart rate sensor is used only after you pick one, and only while you record or look at its page. Readings stay on this phone. Backups keep the average and the highest, not every reading.\n\nMeel only reads your step count from Health Connect, only to show your own history, and never writes there or passes it on. You can take the permission back in Android settings.")
        SectionTitle("Limits")
        Note("Someone with your unlocked phone can open Meel unless app lock is on. A rooted phone can be read by other apps with root access.")
        SectionTitle("Thanks to")
        Note("Maps: OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors, drawn by MapLibre.\nHeights: © Mapterhorn and its open data sources.\nSatellite: Sentinel-2 cloudless 2016 by EOX, CC BY 4.0, contains modified Copernicus Sentinel data 2016.\nEncryption: SQLCipher, © ZETETIC LLC. Argon2kt, © Daniel Hugenroth.\nIcons: Phosphor, MIT. Type: Mona Sans, © GitHub, SIL Open Font License.")
    }
}
