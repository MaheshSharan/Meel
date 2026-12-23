package app.meel.core.map

import android.view.Gravity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.meel.core.design.LocalIsDark
import app.meel.core.design.RoundIcon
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
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import app.meel.core.design.R as DesignR

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val TRACK = "track"
private const val START = "start"
private const val HERE = "here"

data class Position(val latitude: Double, val longitude: Double)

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

    LaunchedEffect(view, isDark) {
        view.getMapAsync { map ->
            map.uiSettings.setAllGesturesEnabled(isInteractive)
            map.uiSettings.isRotateGesturesEnabled = false
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) isFollowing = false
            }
            map.setStyle(if (isDark) DARK_STYLE else LIGHT_STYLE) { style ->
                if (isDark) style.lift()
                listOf(TRACK, START, HERE).forEach { style.addSource(GeoJsonSource(it)) }
                style.addLayer(line("track-edge", paper, 9f))
                style.addLayer(line("track-line", ink, 5.5f))
                style.addLayer(dot("start-dot", START, paper, ink, 5f, 3f))
                style.addLayer(dot("here-dot", HERE, accent, android.graphics.Color.WHITE, 8f, 3f))
                ready = map to style
            }
        }
    }
    LaunchedEffect(ready, track) {
        val (map, style) = ready ?: return@LaunchedEffect
        if (!style.isFullyLoaded || track.isEmpty()) return@LaunchedEffect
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
    ForwardLifecycle(view)
    Box(modifier) {
        AndroidView({ view }, Modifier.fillMaxSize())
        if (here != null && !isFollowing) {
            RoundIcon(
                DesignR.drawable.ic_crosshair, "Follow my position", { isFollowing = true },
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottomInset + 16.dp),
                fill = MaterialTheme.colorScheme.background,
            )
        }
    }
}

/** The stock night style is nearly black. This lifts roads, parks and names so they can be read on the move. */
private fun Style.lift() {
    fun paint(vararg ids: String, property: PropertyValue<*>) = ids.forEach { getLayer(it)?.setProperties(property) }
    paint("background", property = backgroundColor("#1B1B1B"))
    paint("landcover_wood", "landuse_park", property = fillColor("#1C2A21"))
    paint("water", property = fillColor("#14222F"))
    paint("waterway", property = lineColor("#14222F"))
    paint("building", property = fillColor("#242424"))
    paint("highway_path", property = lineColor("#303030"))
    paint("highway_minor", "highway_major_subtle", "highway_motorway_subtle", property = lineColor("#363636"))
    paint("highway_major_inner", property = lineColor("#424242"))
    paint("highway_motorway_inner", property = lineColor("#4C4C4C"))
    paint("highway_name_other", "highway_name_motorway", property = textColor("#A6A6A6"))
    paint("place_other", "place_suburb", "place_village", "place_town", "place_city", "place_city_large", property = textColor("#C4C4C4"))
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
