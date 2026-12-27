package app.meel.feature.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.SectionTitle

/** Also shown on its own when Health Connect asks how Meel uses health data, so it needs no account. */
@Composable
fun PrivacyPage(onBack: () -> Unit) {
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
