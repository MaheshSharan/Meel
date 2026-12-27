package app.meel.core.map

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.sources.VectorSource

/**
 * Google's and Microsoft's building footprints, combined by VIDA under ODbL. OpenStreetMap has few buildings
 * in many towns and villages, which leaves the street map nearly empty there.
 * The host, Source Cooperative, gives no uptime promise. Without it the map only loses these shapes.
 */
private const val FOOTPRINTS = "pmtiles://https://data.source.coop/vida/google-microsoft-open-buildings/pmtiles/goog_msft.pmtiles"
private const val SOURCE = "footprints"
private const val SOURCE_LAYER = "goog_msft_building_footprints"
private const val LEAST_ZOOM = 14f

internal const val BUILDINGS_CREDIT = "Buildings: Google, Microsoft, VIDA (ODbL)"

/** Roads, OpenStreetMap's own buildings and all names stay on top: the footprints are not exact enough to cover a street. */
internal fun Style.addBuildings(isDark: Boolean) {
    addSource(VectorSource(SOURCE, FOOTPRINTS))
    val layer = FillLayer(SOURCE, SOURCE).withProperties(
        fillColor(if (isDark) "#262A36" else "#DCD6CF"),
        fillOutlineColor(if (isDark) "#3A4052" else "#C8C0B6"),
    )
    layer.sourceLayer = SOURCE_LAYER
    layer.minZoom = LEAST_ZOOM
    // The night style draws its buildings under the roads. The day style does not, so go under its first runway.
    val above = layers.firstOrNull { it.id == "building" || it.id.startsWith("aeroway") }
    if (above != null) addLayerBelow(layer, above.id) else addLayer(layer)
}
