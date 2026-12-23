package app.meel.core.map

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.meel.core.model.Fix
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/positron"
private const val TRACK = "track"

/** India Gate, New Delhi. Shown until the first position arrives. */
private val START_VIEW = LatLng(28.6129, 77.2295)

/** Map with the run drawn on it, following the newest position. */
@Composable
fun MeelMap(track: List<Fix>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .camera(CameraPosition.Builder().target(START_VIEW).zoom(14.0).build())
        MapView(context, options).apply { onCreate(null) }
    }
    var ready by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }

    LaunchedEffect(view) {
        view.getMapAsync { map ->
            map.setStyle(STYLE_URL) { style ->
                style.addSource(GeoJsonSource(TRACK))
                style.addLayer(trackLine("track-edge", "#14181A", 9f))
                style.addLayer(trackLine("track-fill", "#FFC20E", 5f))
                ready = map to style
            }
        }
    }
    LaunchedEffect(ready, track) {
        val (map, style) = ready ?: return@LaunchedEffect
        val points = track.map { Point.fromLngLat(it.longitude, it.latitude) }
        style.getSourceAs<GeoJsonSource>(TRACK)?.setGeoJson(LineString.fromLngLats(points))
        track.lastOrNull()?.let { map.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 16.0)) }
    }
    ForwardLifecycle(view)
    AndroidView(factory = { view }, modifier = modifier)
}

private fun trackLine(id: String, color: String, width: Float) = LineLayer(id, TRACK).withProperties(
    lineColor(Color.parseColor(color)),
    lineWidth(width),
    lineCap(Property.LINE_CAP_ROUND),
    lineJoin(Property.LINE_JOIN_ROUND),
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
