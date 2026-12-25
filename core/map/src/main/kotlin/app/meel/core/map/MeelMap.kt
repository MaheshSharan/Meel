package app.meel.core.map

import android.util.Log
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.meel.core.design.LocalIsDark
import app.meel.core.design.RoundIcon
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import app.meel.core.design.R as DesignR

private const val TRACK = "track"
private const val START = "start"
private const val HERE = "here"
private const val RETRY_MILLIS = 15_000L

data class Position(val latitude: Double, val longitude: Double)

/** Which map to draw. Set once for the whole app. */
class MapChoice(
    val source: MapSource = MapSource.OPEN,
    val look: MapLook = MapLook.STANDARD,
    val googleKey: String? = null,
    val onLook: (MapLook) -> Unit = {},
)

val LocalMapChoice = compositionLocalOf { MapChoice() }

/**
 * Monochrome street map. With [here] it follows the person until they drag it.
 * Without, it frames the whole [track].
 */
@Composable
fun MeelMap(track: List<Position>, modifier: Modifier = Modifier, here: Position? = null, bottomInset: Dp = 0.dp, isInteractive: Boolean = true) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = LocalIsDark.current
    val ink = MaterialTheme.colorScheme.primary.toArgb()
    val paper = MaterialTheme.colorScheme.background.toArgb()
    val accent = MaterialTheme.colorScheme.secondary.toArgb()
    val choice = LocalMapChoice.current
    val view = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(!isInteractive)
            .logoEnabled(false)
            .compassEnabled(false)
            .attributionGravity(Gravity.BOTTOM or Gravity.START)
            .attributionMargins(IntArray(4) { with(density) { 12.dp.roundToPx() } })
            .attributionTintColor(android.graphics.Color.GRAY)
            .camera(CameraPosition.Builder().target(LatLng(22.0, 79.0)).zoom(if (here == null && track.isEmpty()) 3.0 else 15.5).build())
        MapView(context, options).apply {
            onCreate(null)
            setMaximumFps(30) // smooth enough for a map, and much easier on the battery during a run
        }
    }
    var ready by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }
    var isFollowing by remember { mutableStateOf(true) }
    var hasFramed by remember { mutableStateOf(false) }
    var google by remember { mutableStateOf<GoogleTiles.Session?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var stops by remember { mutableIntStateOf(0) }
    val ground = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    /** No signal and no saved copy of the style, so only the route is drawn. */
    var isBare by remember { mutableStateOf(false) }

    LaunchedEffect(view) {
        view.getMapAsync { map ->
            map.uiSettings.setAllGesturesEnabled(isInteractive)
            map.uiSettings.isRotateGesturesEnabled = false
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) isFollowing = false
            }
            map.addOnCameraIdleListener { stops++ }
        }
    }
    DisposableEffect(view) {
        val listener = MapView.OnDidFailLoadingMapListener { message ->
            Log.w("MeelMap", "Map style did not load: $message")
            isBare = true
        }
        view.addOnDidFailLoadingMapListener(listener)
        onDispose { view.removeOnDidFailLoadingMapListener(listener) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isBare, isDark, lifecycle) {
        if (!isBare) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isBare) {
                delay(RETRY_MILLIS)
                if (OpenStyle.isReachable(isDark)) isBare = false
            }
        }
    }
    LaunchedEffect(view, isDark, choice.source, choice.look, choice.googleKey, isBare) {
        val key = choice.googleKey?.takeIf { choice.source == MapSource.GOOGLE && !isBare }
        val answer = key?.let { GoogleTiles.open(it, choice.look, isDark) }
        google = answer?.getOrNull()
        // Without Google's answer the open map still works.
        problem = answer?.exceptionOrNull()?.message
        val session = google
        val isPicture = session != null && choice.look == MapLook.SATELLITE
        ready = null
        view.getMapAsync { map ->
            map.uiSettings.isAttributionEnabled = session == null
            val builder = Style.Builder()
            when {
                isBare -> builder.fromJson(OpenStyle.bare(ground))
                session != null -> builder.fromJson(session.style)
                else -> builder.fromUri(OpenStyle.url(isDark))
            }
            map.setStyle(builder) { style ->
                if (session == null && isDark && !isBare) style.lift()
                listOf(TRACK, START, HERE).forEach { style.addSource(GeoJsonSource(it)) }
                val isWhite = isDark || isPicture
                style.addLayer(line("track-edge", if (isWhite) accent else paper, 9f))
                style.addLayer(line("track-line", if (isWhite) android.graphics.Color.WHITE else ink, 5f))
                style.addLayer(dot("start-dot", START, paper, ink, 5f, 3f))
                style.addLayer(dot("here-dot", HERE, accent, android.graphics.Color.WHITE, 8f, 3f))
                ready = map to style
            }
        }
    }
    LaunchedEffect(ready, track) {
        val (map, style) = ready ?: return@LaunchedEffect
        if (track.isEmpty()) return@LaunchedEffect
        val points = track.map { Point.fromLngLat(it.longitude, it.latitude) }
        style.getSourceAs<GeoJsonSource>(TRACK)?.setGeoJson(LineString.fromLngLats(points))
        style.getSourceAs<GeoJsonSource>(START)?.setGeoJson(points.first())
        if (here == null && !hasFramed && track.size > 1) {
            hasFramed = true
            val bounds = LatLngBounds.Builder().apply { track.forEach { include(LatLng(it.latitude, it.longitude)) } }.build()
            val padding = with(density) { 40.dp.roundToPx() }
            view.post { map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, padding, padding, padding, padding + with(density) { bottomInset.roundToPx() })) }
        }
    }
    LaunchedEffect(ready, here, isFollowing) {
        val (map, style) = ready ?: return@LaunchedEffect
        if (here == null) return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(HERE)?.setGeoJson(Point.fromLngLat(here.longitude, here.latitude))
        if (!isFollowing) return@LaunchedEffect
        val camera = CameraPosition.Builder()
            .target(LatLng(here.latitude, here.longitude))
            .padding(0.0, 0.0, 0.0, with(density) { bottomInset.toPx().toDouble() })
            .apply { if (map.cameraPosition.zoom < 12) zoom(16.0) }
            .build()
        if (map.cameraPosition.zoom < 12) map.moveCamera(CameraUpdateFactory.newCameraPosition(camera)) else map.easeCamera(CameraUpdateFactory.newCameraPosition(camera), 900)
    }
    var credit by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(google, stops) {
        val session = google ?: return@LaunchedEffect
        val map = ready?.first ?: return@LaunchedEffect
        delay(1_500)
        credit = GoogleTiles.copyright(session, map.projection.visibleRegion.latLngBounds, map.cameraPosition.zoom) ?: credit
    }
    ForwardLifecycle(view)
    Box(modifier) {
        AndroidView({ view }, Modifier.fillMaxSize())
        val small = MaterialTheme.typography.labelSmall
        if (google != null) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 72.dp, bottom = bottomInset + 10.dp)) {
                val shade = small.copy(shadow = Shadow(MaterialTheme.colorScheme.background, blurRadius = 6f))
                Text("Google Maps", style = shade)
                credit?.let { Text(it, style = shade, maxLines = 2) }
            }
        }
        if (isBare) {
            Text(
                "No signal for the map. Your route is still drawn.",
                Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 72.dp, bottom = bottomInset + 12.dp).clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 8.dp),
                style = small,
            )
        }
        problem?.takeIf { !isBare }?.let {
            Text(
                it, Modifier.align(Alignment.Center).padding(24.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.background).padding(12.dp),
                MaterialTheme.colorScheme.error, style = small,
            )
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = bottomInset + 12.dp), Arrangement.spacedBy(8.dp)) {
            if (isInteractive && google != null) LookButton(choice)
            if (here != null && !isFollowing) {
                RoundIcon(DesignR.drawable.ic_crosshair, "Follow my position", { isFollowing = true }, fill = MaterialTheme.colorScheme.background)
            }
        }
    }
}

@Composable
private fun LookButton(choice: MapChoice) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        RoundIcon(DesignR.drawable.ic_stack, "Map type", { isOpen = true }, fill = MaterialTheme.colorScheme.background)
        DropdownMenu(isOpen, { isOpen = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            MapLook.entries.forEach { look ->
                DropdownMenuItem(
                    { Text(look.label, style = MaterialTheme.typography.titleSmall) },
                    { choice.onLook(look); isOpen = false },
                    trailingIcon = { if (look == choice.look) Icon(painterResource(DesignR.drawable.ic_check), "Selected", Modifier.size(18.dp)) },
                )
            }
        }
    }
}

private fun line(id: String, color: Int, width: Float) = LineLayer(id, TRACK).withProperties(
    lineColor(color), lineWidth(width), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
)

private fun dot(id: String, source: String, fill: Int, edge: Int, radius: Float, stroke: Float) = CircleLayer(id, source).withProperties(
    circleColor(fill), circleRadius(radius), circleStrokeColor(edge), circleStrokeWidth(stroke),
)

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
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
}
