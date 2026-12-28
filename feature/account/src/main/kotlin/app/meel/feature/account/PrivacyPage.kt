package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.meel.core.design.ButtonKind
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page

/**
 * Also shown on its own when Health Connect asks how Meel uses health data, so it needs no account.
 * There it has no way to the licenses, so [onLicenses] is null.
 */
@Composable
fun PrivacyPage(onBack: () -> Unit, onLicenses: (() -> Unit)? = null) {
    val build = hiltViewModel<BuildViewModel>()
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Page("Privacy and credits", onBack = onBack) {
        Note("Meel $version")
        AboutCard(
            "What stays here",
            "Your account, activities, routes, steps and settings are in an encrypted database on this phone. Meel has no server, no ads and no tracking. " +
                "Backups, GPX files and pictures go where you save or send them.\n\n" +
                "Two things are kept without encryption: map pictures you have looked at or saved, and shared files until Meel clears them.",
        )
        AboutCard(
            "What goes out",
            "Maps come from OpenFreeMap, building shapes from Source Cooperative, satellite pictures from EOX and ground heights from Mapterhorn. " +
                "Their servers see which area is asked for and your internet address, never your name or your account. " +
                "A map that follows you asks for the area you are in, and opening an activity can ask for the heights along its route.\n\n" +
                if (build.hasPlayServices) {
                    "Your position comes from Google Play services. If Google Location Accuracy is on in Android settings, Google may receive your location " +
                        "and details of nearby networks. Steps while Meel is closed are counted by Google Play services on this phone.\n\n"
                } else {
                    "Your position comes from the phone's own GPS. Steps are read from the phone's step counter and, if you allow it, from Health Connect.\n\n"
                } +
                "If you add an ArcGIS key, satellite pictures come from Esri, which sees the key and the area you look at.\n\n" +
                "If you turn on Google Maps, maps come from Google, which then sees your key and the area you look at. Offline areas and ground heights still come from the services above.\n\n" +
                (if (build.hasGoogle) "If you sign in with Google, Google learns that you use Meel.\n\n" else "") +
                if (build.updatesItself) {
                    "To look for a new version Meel asks GitHub, and downloads an update from there if you choose it. GitHub sees your internet address. " +
                        "You can switch the check off under Account, Updates."
                } else {
                    "Meel does not look for new versions itself. Where you got it from does."
                },
        )
        AboutCard("Health data", "A heart rate sensor is used only after you pick one, and only while you record or look at its page. Readings stay on this phone. Backups keep the average, the highest and the time in each zone, not every reading.\n\nMeel only reads your step count from Health Connect, only to show your own history, and never writes there or passes it on. You can take the permission back in Android settings.")
        AboutCard("Limits", "Someone with your unlocked phone can open Meel unless app lock is on. A rooted phone can be read by other apps with root access.")
        AboutCard(
            "Thanks to",
            "Maps: OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors, drawn by MapLibre.\n" +
                "Buildings: Google Open Buildings and Microsoft, combined by VIDA (ODbL 1.0), served by Source Cooperative.\n" +
                "Heights: © Mapterhorn and its open data sources.\n" +
                "Satellite: Sentinel-2 cloudless 2016 by EOX, CC BY 4.0, contains modified Copernicus Sentinel data 2016.\n" +
                "Optional satellite: Powered by Esri (Esri, Vantor, Earthstar Geographics and the GIS User Community).\n" +
                "Encryption: SQLCipher, © ZETETIC LLC. Argon2kt, © Daniel Hugenroth.\nIcons: Phosphor, MIT. Type: Mona Sans, © GitHub, SIL Open Font License.",
        )
        if (onLicenses != null) MeelButton("Open source licenses", onLicenses, Modifier.padding(top = 14.dp), ButtonKind.SECONDARY)
    }
}

@Composable
private fun AboutCard(title: String, text: String) = MeelCard(Modifier.padding(top = 14.dp)) {
    CardTitle(title)
    Note(text)
}
