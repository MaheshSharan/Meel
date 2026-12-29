package app.meel.core.map

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.rememberSecretState
import app.meel.core.map.R as MapR

private const val SIGN_UP = "https://location.arcgis.com/sign-up/"

/** ArcGIS keys are long and hold only these characters, so nothing else reaches the address they are put into. */
internal fun isPlausibleEsriKey(key: String) = Regex("[A-Za-z0-9._-]{20,1000}").matches(key)

/** Adds or removes the key for sharp satellite pictures, right where the satellite map is picked. */
@Composable
internal fun SharpSatellite(choice: MapChoice) {
    val save = choice.onEsriKey ?: return
    var isAdding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (choice.esriKey != null) {
            Note(stringResource(MapR.string.map_key_saved))
            MeelButton(stringResource(MapR.string.map_key_remove), { save(null) }, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_trash)
        } else if (!isAdding) {
            Note(stringResource(MapR.string.map_key_offer))
            MeelButton(stringResource(MapR.string.map_key_add), { isAdding = true }, kind = ButtonKind.SECONDARY)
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
    val field = rememberSecretState()
    val key = field.text.toString().trim()
    Note(stringResource(MapR.string.map_key_how))
    MeelButton(stringResource(MapR.string.map_key_get), {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SIGN_UP)))
        } catch (e: ActivityNotFoundException) {
            Log.w("SharpSatellite", "No browser to open the sign-up page: ${e.javaClass.simpleName}")
        }
    }, Modifier, ButtonKind.SECONDARY, R.drawable.ic_globe_hemisphere_west)
    Field(field, stringResource(MapR.string.map_key_field), isPassword = true, placeholder = stringResource(MapR.string.map_key_paste))
    MeelButton(stringResource(MapR.string.map_key_save), { save(key) }, isEnabled = isPlausibleEsriKey(key))
}
