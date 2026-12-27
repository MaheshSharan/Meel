package app.meel.core.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.net.Uri
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.R
import org.maplibre.android.offline.OfflineManager

private const val SIGN_UP = "https://location.arcgis.com/sign-up/"

/** ArcGIS keys are long and hold only these characters, so nothing else reaches the address they are put into. */
internal fun isPlausibleEsriKey(key: String) = Regex("[A-Za-z0-9._-]{20,1000}").matches(key)

/** Adds or removes the key for sharp satellite pictures, right where the satellite map is picked. */
@Composable
internal fun SharpSatellite(choice: MapChoice) {
    val save = choice.onEsriKey ?: return
    val context = LocalContext.current
    var isAdding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (choice.esriKey != null) {
            Note("Your ArcGIS key is saved and goes only to Esri. It is checked when the satellite map loads.")
            MeelButton("Remove key", {
                forgetViewedPictures(context)
                save(null)
            }, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_trash)
        } else if (!isAdding) {
            Note("Free satellite pictures are soft up close. A free ArcGIS key, with no billing, makes them sharp.")
            MeelButton("Add satellite key", { isAdding = true }, kind = ButtonKind.SECONDARY)
        } else {
            KeyEntry { key ->
                isAdding = false
                save(key)
            }
        }
    }
}

@Composable
private fun KeyEntry(save: (String?) -> Unit) {
    val context = LocalContext.current
    val field = rememberTextFieldState()
    val key = field.text.toString().trim()
    Note("Create a free ArcGIS Location Platform account, then an API key with the basemap privileges. Keys expire after at most a year.")
    MeelButton("Get a free key", {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SIGN_UP)))
        } catch (e: ActivityNotFoundException) {
            Log.w("SharpSatellite", "No browser to open the sign-up page: ${e.javaClass.simpleName}")
        }
    }, Modifier, ButtonKind.SECONDARY, R.drawable.ic_globe_hemisphere_west)
    Field(field, "Your ArcGIS key", isPassword = true)
    MeelButton("Save key", { save(key) }, isEnabled = isPlausibleEsriKey(key))
}

/** The map's cache holds picture addresses with the key in them, so it is emptied with the key. */
private fun forgetViewedPictures(context: Context) {
    OfflineManager.getInstance(context).clearAmbientCache(object : OfflineManager.FileSourceCallback {
        override fun onSuccess() = Unit
        override fun onError(message: String) {
            Log.w("SharpSatellite", "Map cache was not cleared: $message")
        }
    })
}
