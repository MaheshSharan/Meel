package app.meel.core.map

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.meel.core.design.LocalIsDark
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource
import app.meel.core.model.Position
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

private const val RETRY_MILLIS = 15_000L
private const val FOLLOW_ZOOM = 16.0

/** Room around the map that something else covers, in pixels. */
internal data class Insets(val top: Int, val bottom: Int)

/** One map on the screen: its view, what is loaded and whether it follows the person. */
@Stable
internal class MapScene(val view: MapView) : RememberObserver {
    var map by mutableStateOf<MapLibreMap?>(null)
    var layers by mutableStateOf<MapLayers?>(null)
    var google by mutableStateOf<GoogleTiles.Session?>(null)

    /** The satellite picture on the open map. */
    var imagery by mutableStateOf(FREE_IMAGERY)

    /** Google's or Esri's own words when the key was refused. */
    var problem by mutableStateOf<String?>(null)

    /** Google Maps is chosen but did not answer, so another map stands in. */
    var isGoogleUnreached by mutableStateOf(false)

    var isOnline by mutableStateOf(true)

    /** Goes up to ask Google again. */
    var retries by mutableIntStateOf(0)

    /** No signal and no saved copy of the style, so only the route is drawn. */
    var isBare by mutableStateOf(false)

    /** Set while Google or Esri has not answered and the free map stands in. */
    var isAsking = false

    /** The stand-in did not load. */
    var hasStandInFailed by mutableStateOf(false)
    var isFollowing by mutableStateOf(true)

    /** Goes up each time the camera comes to rest. */
    var stops by mutableIntStateOf(0)

    /** Which drawing the camera was last fitted to, see [MapContent.framing]. */
    var framed: Int? = null

    override fun onRemembered() = Unit

    // Also when the screen is dropped before it was ever shown, where no effect runs to clean up.
    override fun onForgotten() = view.onDestroy()

    override fun onAbandoned() = view.onDestroy()

    /** What is needed to show the same part of the map again. */
    fun camera(): DoubleArray? = map?.cameraPosition?.let { camera ->
        val target = camera.target ?: return null
        doubleArrayOf(target.latitude, target.longitude, camera.zoom, if (isFollowing) 1.0 else 0.0, framed?.toDouble() ?: Double.NaN)
    }

    fun frame(spots: List<Position>, insets: Insets, edge: Int) {
        val map = map ?: return
        val bounds = LatLngBounds.Builder().apply { spots.forEach { include(LatLng(it.latitude, it.longitude)) } }.build()
        view.post { map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, edge, edge + insets.top, edge, edge + insets.bottom)) }
    }

    fun follow(here: Position, insets: Insets) {
        val map = map ?: return
        val isFar = map.cameraPosition.zoom < 12
        val camera = CameraPosition.Builder().target(LatLng(here.latitude, here.longitude))
            .padding(0.0, insets.top.toDouble(), 0.0, insets.bottom.toDouble())
            .apply { if (isFar) zoom(FOLLOW_ZOOM) }
            .build()
        val update = CameraUpdateFactory.newCameraPosition(camera)
        if (isFar) map.moveCamera(update) else map.easeCamera(update, 900)
    }

    fun area(): MapArea? = map?.projection?.visibleRegion?.latLngBounds?.let { MapArea(it.latitudeNorth, it.latitudeSouth, it.longitudeEast, it.longitudeWest) }
}

@Composable
internal fun rememberMapScene(isEmpty: Boolean, isInteractive: Boolean): MapScene {
    val context = LocalContext.current
    // Kept while the screen is rebuilt, for example when the phone is turned or the app comes back after being closed.
    var saved by rememberSaveable { mutableStateOf<DoubleArray?>(null) }
    val scene = remember {
        val kept = saved
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(!isInteractive)
            .logoEnabled(false)
            .compassEnabled(false)
            .attributionGravity(Gravity.BOTTOM or Gravity.START)
            .attributionTintColor(Color.GRAY)
            .camera(
                CameraPosition.Builder().target(LatLng(kept?.get(0) ?: 22.0, kept?.get(1) ?: 79.0))
                    .zoom(kept?.get(2) ?: if (isEmpty) 3.0 else 15.5).build(),
            )
        val network = context.getSystemService(ConnectivityManager::class.java)
        MapScene(
            MapView(context, options).apply {
                onCreate(null)
                setMaximumFps(30) // smooth enough for a map, and much easier on the battery during a run
            },
        ).apply {
            isOnline = network.getNetworkCapabilities(network.activeNetwork)?.reachesInternet() == true
            if (kept != null) {
                isFollowing = kept[3] == 1.0
                framed = kept[4].takeUnless { it.isNaN() }?.toInt()
            }
        }
    }
    DisposableEffect(scene) {
        val listener = MapView.OnDidFailLoadingMapListener { message ->
            Log.w("MeelMap", "Map style did not load: $message")
            // Google or Esri may still answer.
            if (scene.isAsking) scene.hasStandInFailed = true else scene.isBare = true
        }
        scene.view.addOnDidFailLoadingMapListener(listener)
        scene.view.getMapAsync { map ->
            map.uiSettings.setAllGesturesEnabled(isInteractive)
            map.uiSettings.isRotateGesturesEnabled = false
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) scene.isFollowing = false
            }
            map.addOnCameraIdleListener {
                scene.stops++
                saved = scene.camera()
            }
            scene.map = map
        }
        onDispose { scene.view.removeOnDidFailLoadingMapListener(listener) }
    }
    WatchSignal(scene)
    RetryWhenBare(scene)
    ForwardLifecycle(scene.view)
    return scene
}

/**
 * Loads the ground: Google with a key, otherwise the open map, otherwise nothing but a colour. While Google or Esri
 * still has to answer, the open map is shown, so the map and the route do not wait for them on a weak signal.
 */
@Composable
internal fun LoadGround(scene: MapScene, choice: MapChoice) {
    val isDark = LocalIsDark.current
    val colors = MaterialTheme.colorScheme
    val ground = colors.surfaceContainer.toArgb()
    val scale = LocalDensity.current.density
    val map = scene.map
    LaunchedEffect(map, isDark, choice.source, choice.look, choice.googleKey, choice.esriKey, scene.isBare, scene.retries) {
        if (map == null) return@LaunchedEffect
        val isBare = scene.isBare
        fun show(session: GoogleTiles.Session?, imagery: Imagery, withoutMap: Boolean = isBare) {
            scene.google = session
            scene.imagery = imagery
            scene.layers = null
            map.uiSettings.isAttributionEnabled = session == null
            val builder = when {
                withoutMap -> Style.Builder().fromJson(OpenStyle.bare(ground))
                session != null -> Style.Builder().fromJson(session.style)
                else -> Style.Builder().fromUri(OpenStyle.url(isDark, choice.look))
            }
            map.setStyle(builder) { style ->
                if (session == null && !withoutMap) OpenStyle.dress(style, isDark, choice.look, imagery)
                val isWhite = isDark || choice.look == MapLook.SATELLITE && !withoutMap
                val ink = Ink(
                    line = if (isWhite) Color.WHITE else 0xFF14161C.toInt(), edge = if (isWhite) 0xFF2B64C4.toInt() else Color.WHITE,
                    accent = colors.secondary.toArgb(), pill = if (isWhite) 0xFF2A2F3C.toInt() else 0xFF14161C.toInt(), onPill = Color.WHITE, scale = scale,
                )
                scene.layers = MapLayers(style, ink)
            }
        }
        val googleKey = choice.googleKey?.takeIf { choice.source == MapSource.GOOGLE && !isBare }
        // Without a signal Google would stay empty, while the open map can show saved areas.
        val isCutOff = googleKey != null && !scene.isOnline
        val key = googleKey.takeUnless { isCutOff }
        val sharpKey = choice.esriKey?.takeIf { choice.look == MapLook.SATELLITE && !isBare }
        // Answers from earlier are used at once, without showing the open map first.
        val earlier = key?.let { GoogleTiles.earlier(it, choice.look, isDark) }
        val earlierSharp = sharpKey?.takeIf { key == null }?.let(EsriImagery::earlier)
        scene.problem = null
        scene.isGoogleUnreached = isCutOff
        scene.hasStandInFailed = false
        scene.isAsking = earlier == null && earlierSharp == null && (key != null || sharpKey != null)
        if (!scene.isAsking) {
            show(earlier, earlierSharp ?: FREE_IMAGERY)
            return@LaunchedEffect
        }
        show(null, FREE_IMAGERY)
        // With no signal the open map fails long before Google or Esri gives up, and the route is still wanted.
        val fallback = launch {
            snapshotFlow { scene.hasStandInFailed }.first { it }
            show(null, FREE_IMAGERY, withoutMap = true)
        }
        val answer = key?.let { GoogleTiles.open(it, choice.look, isDark) }
        val session = answer?.getOrNull()
        val sharp = sharpKey?.takeIf { session == null }?.let { EsriImagery.open(it) }
        val imagery = sharp?.getOrNull()
        fallback.cancel()
        // Without Google's or Esri's answer the free map still works.
        // A refused key is shown over the map. No signal is only worth a quiet line, and only when Google was chosen.
        val failure = answer?.exceptionOrNull()
        scene.problem = (failure as? GoogleRefusal)?.message ?: (sharp?.exceptionOrNull() as? EsriRefusal)?.message
        scene.isGoogleUnreached = isCutOff || failure != null && failure !is GoogleRefusal
        scene.isAsking = false
        when {
            session != null || imagery != null -> show(session, imagery ?: FREE_IMAGERY)
            scene.hasStandInFailed -> scene.isBare = true
        }
    }
}

/** Frames the whole drawing when it is another one, or follows [here] until the map is dragged. */
@Composable
internal fun MoveCamera(scene: MapScene, content: MapContent, here: Position?, insets: Insets) {
    val edge = with(LocalDensity.current) { 40.dp.roundToPx() }
    LaunchedEffect(scene.layers, content) {
        val layers = scene.layers ?: return@LaunchedEffect
        layers.draw(content) { scene.layers === layers }
        if (here != null || scene.framed == content.framing) return@LaunchedEffect
        val spots = content.track + content.route + content.heat.flatten()
        if (spots.size > 1) {
            scene.framed = content.framing
            scene.frame(spots, insets, edge)
        }
    }
    LaunchedEffect(scene.layers, here, scene.isFollowing, insets) {
        val layers = scene.layers ?: return@LaunchedEffect
        layers.place(here)
        if (here != null && scene.isFollowing) scene.follow(here, insets)
    }
    LaunchedEffect(scene.map, insets) {
        val margin = edge * 3 / 10
        scene.map?.uiSettings?.setAttributionMargins(margin, margin, margin, margin + insets.bottom)
    }
}

/** Follows whether the phone can reach the internet, so a map that loses it can say so. */
@Composable
private fun WatchSignal(scene: MapScene) {
    val context = LocalContext.current
    DisposableEffect(scene) {
        val network = context.getSystemService(ConnectivityManager::class.java)
        fun update(isOnline: Boolean) {
            if (isOnline && !scene.isOnline && scene.isGoogleUnreached) scene.retries++
            scene.isOnline = isOnline
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(changed: Network, capabilities: NetworkCapabilities) = update(capabilities.reachesInternet())

            override fun onLost(lost: Network) = update(false)
        }
        network.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { network.unregisterNetworkCallback(callback) }
    }
}

private fun NetworkCapabilities.reachesInternet() = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

@Composable
private fun RetryWhenBare(scene: MapScene) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(scene.isBare, lifecycle) {
        if (!scene.isBare) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (scene.isBare) {
                delay(RETRY_MILLIS)
                if (OpenStyle.isReachable()) scene.isBare = false
            }
        }
    }
}

@Composable
private fun ForwardLifecycle(view: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        val memory = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) view.onLowMemory()
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Still sent by older Android versions")
            override fun onLowMemory() = view.onLowMemory()
        }
        view.context.registerComponentCallbacks(memory)
        onDispose {
            view.context.unregisterComponentCallbacks(memory)
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
        }
    }
}
