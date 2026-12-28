package app.meel.core.map

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.map.R as MapR
import app.meel.core.model.MapLook
import app.meel.core.model.Position
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/**
 * A street, satellite or terrain map with Meel's drawing on top. With [here] it follows the person until they drag it.
 * Without, it frames everything in [content]. [topInset] and [bottomInset] are covered by something else.
 * [onArea] hears which area is on the screen each time the map comes to rest.
 */
@Composable
fun MeelMap(
    content: MapContent,
    modifier: Modifier = Modifier,
    here: Position? = null,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    isInteractive: Boolean = true,
    onArea: ((MapArea) -> Unit)? = null,
) {
    if (LocalInspectionMode.current) {
        // Previews have no graphics library for the map.
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
        return
    }
    val choice = LocalMapChoice.current
    val density = LocalDensity.current
    val insets = remember(topInset, bottomInset, density) { with(density) { Insets(topInset.roundToPx(), bottomInset.roundToPx()) } }
    val scene = rememberMapScene(isEmpty = here == null && content == MapContent(), isInteractive)
    LoadGround(scene, choice)
    MoveCamera(scene, content, here, insets)
    val report by rememberUpdatedState(onArea)
    LaunchedEffect(scene, scene.stops) { if (scene.stops > 0) scene.area()?.let { report?.invoke(it) } }

    val isLocked = LocalMapLocked.current
    Box(if (isLocked) modifier.clearAndSetSemantics {} else modifier) {
        AndroidView({ scene.view }, Modifier.fillMaxSize()) { view ->
            view.importantForAccessibility =
                if (isLocked) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        Credits(scene, choice, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 76.dp, bottom = bottomInset + 10.dp))
        Problem(scene)
        if (isInteractive) Controls(scene, choice, here != null, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = bottomInset + 12.dp))
    }
}

@Composable
private fun Controls(scene: MapScene, choice: MapChoice, canFollow: Boolean, modifier: Modifier) {
    var isChoosing by remember { mutableStateOf(false) }
    val fill = MaterialTheme.colorScheme.surfaceContainerLow
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        if (choice.onLook != null) RoundIcon(R.drawable.ic_stack, stringResource(MapR.string.map_type), { isChoosing = true }, fill = fill)
        if (canFollow && !scene.isFollowing) RoundIcon(R.drawable.ic_crosshair, stringResource(MapR.string.map_follow), { scene.isFollowing = true }, fill = fill)
    }
    if (isChoosing) LookSheet(choice) { isChoosing = false }
}

/** The names each map source asks to be shown. The street map has them behind its own info button. */
@Composable
private fun Credits(scene: MapScene, choice: MapChoice, modifier: Modifier) {
    val google = scene.google
    // Another look has other suppliers, so names from before are dropped with the session.
    var suppliers by remember(google) { mutableStateOf<String?>(null) }
    LaunchedEffect(google, scene.map) {
        val map = scene.map
        if (google == null || map == null) return@LaunchedEffect
        // While the map follows someone it stops about every second, so only the latest stop counts and requests stay rare.
        snapshotFlow { scene.stops }.conflate().collect {
            delay(1_500)
            suppliers = GoogleTiles.copyright(google, map.projection.visibleRegion.latLngBounds, map.cameraPosition.zoom) ?: suppliers
            delay(5_000)
        }
    }
    val small = MaterialTheme.typography.labelSmall
    val names = when {
        google != null -> listOfNotNull("Google Maps", suppliers).joinToString("\n")
        choice.look == MapLook.SATELLITE -> "${scene.imagery.credit}, © OpenStreetMap"
        choice.look == MapLook.TERRAIN -> OpenStyle.TERRAIN_CREDIT
        else -> OpenStyle.STREET_CREDIT
    }
    val unreached = stringResource(MapR.string.map_google_unreached)
    val offline = stringResource(MapR.string.map_google_offline)
    val text = when {
        scene.isBare -> stringResource(MapR.string.map_no_signal)
        scene.isGoogleUnreached -> "$unreached\n$names"
        // Google's pictures are not kept on the phone, so new places stay empty until the signal is back.
        google != null && !scene.isOnline -> "$offline\n$names"
        else -> names
    }
    if (scene.isBare) {
        Text(text, modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 8.dp), style = small)
    } else {
        // Beside the info button of the open maps.
        Text(text, modifier.padding(start = if (google == null) 28.dp else 0.dp), style = small.copy(shadow = Shadow(MaterialTheme.colorScheme.background, blurRadius = 8f)))
    }
}

@Composable
private fun BoxScope.Problem(scene: MapScene) {
    val text = scene.problem?.takeIf { !scene.isBare } ?: return
    Text(
        text, Modifier.align(Alignment.Center).padding(24.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.background).padding(12.dp),
        MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall,
    )
}
