package app.meel.core.map

import android.util.Log
import app.meel.core.model.MapLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.hillshadeAccentColor
import org.maplibre.android.style.layers.PropertyFactory.hillshadeExaggeration
import org.maplibre.android.style.layers.PropertyFactory.hillshadeHighlightColor
import org.maplibre.android.style.layers.PropertyFactory.hillshadeShadowColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.rasterBrightnessMin
import org.maplibre.android.style.layers.PropertyFactory.rasterContrast
import org.maplibre.android.style.layers.PropertyFactory.rasterSaturation
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/liberty"
internal const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

/**
 * Sentinel-2 cloudless for 2016. The only worldwide year under CC BY 4.0, which allows any use.
 * Later years are for non-commercial use, and 2017 covers little beyond Europe. One pixel is 10 m.
 */
private const val SATELLITE = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/GoogleMapsCompatible/{z}/{y}/{x}.jpg"
private const val HEIGHTS = "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp"
private const val PICTURE = "picture"
private const val HILLS = "hills"

/** The free maps that need no key. */
internal object OpenStyle {
    const val SATELLITE_CREDIT = "Sentinel-2 cloudless 2016 by EOX (contains modified Copernicus Sentinel data 2016), © OpenStreetMap"
    const val STREET_CREDIT = BUILDINGS_CREDIT
    const val TERRAIN_CREDIT = "Heights © Mapterhorn, © OpenStreetMap · $BUILDINGS_CREDIT"

    /** Satellite uses the dark style too, because its light names stay readable on a picture. */
    fun url(isDark: Boolean, look: MapLook) = if (isDark || look == MapLook.SATELLITE) DARK_STYLE else LIGHT_STYLE

    /** Plain ground without any map. The route and position can still be drawn on it with no signal. */
    fun bare(ground: Int): String {
        val color = "#%06X".format(ground and 0xFFFFFF)
        return """{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"$color"}}]}"""
    }

    suspend fun isReachable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val connection = URL(DARK_STYLE).openConnection() as HttpURLConnection
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            try {
                connection.responseCode == 200
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            Log.d("OpenStyle", "Map still out of reach: ${e.javaClass.simpleName}")
            false
        }
    }

    fun dress(style: Style, isDark: Boolean, look: MapLook) {
        if (look == MapLook.SATELLITE) {
            style.overPicture()
            return
        }
        if (isDark) style.lift()
        style.addBuildings(isDark)
        if (look == MapLook.TERRAIN) style.addHills(isDark)
    }
}

private fun Style.paint(vararg ids: String, property: PropertyValue<*>) = ids.forEach { getLayer(it)?.setProperties(property) }

/** The stock night style is nearly black. This lifts it to slate, so roads, parks and names can be read on the move. */
private fun Style.lift() {
    paint("background", property = backgroundColor("#1A1D26"))
    paint("landuse_residential", property = fillColor("#1F222D"))
    paint("landcover_wood", "landuse_park", property = fillColor("#1C3029"))
    paint("water", property = fillColor("#101E2E"))
    paint("waterway", property = lineColor("#17293D"))
    paint("building", property = fillColor("#262A36"))
    paint("building", property = fillOutlineColor("#2F3443"))
    paint("highway_path", property = lineColor("#4A5165"))
    paint("highway_minor", "highway_major_subtle", "highway_motorway_subtle", property = lineColor("#3D4456"))
    paint("highway_major_casing", "highway_motorway_casing", property = lineColor("#262B38"))
    paint("highway_major_inner", property = lineColor("#525B72"))
    paint("highway_motorway_inner", property = lineColor("#626D88"))
    paint("highway_name_other", "highway_name_motorway", "water_name", property = textColor("#A9B1C4"))
    paint("place_other", "place_suburb", "place_village", "place_town", "place_city", "place_city_large", property = textColor("#D5DAE6"))
}

/** Shades slopes right under the first road or river, so streets and names stay on top. */
private fun Style.addHills(isDark: Boolean) {
    val tiles = TileSet("2.2.0", HEIGHTS).apply {
        encoding = "terrarium"
        setMaxZoom(12f)
        attribution = "<a href=\"https://mapterhorn.com/attribution\">© Mapterhorn</a>"
    }
    addSource(RasterDemSource(HILLS, tiles, 512))
    val layer = HillshadeLayer(HILLS, HILLS).withProperties(
        hillshadeExaggeration(0.6f),
        hillshadeShadowColor(arrayOf(if (isDark) "#07080C" else "#4B4F5C")),
        hillshadeHighlightColor(arrayOf(if (isDark) "#6E7A9C" else "#FFFFFF")),
        hillshadeAccentColor(if (isDark) "#0B0D14" else "#6B7080"),
    )
    val firstLine = layers.firstOrNull { it is LineLayer && it.id.startsWith("waterway") }?.id
    if (firstLine != null) addLayerBelow(layer, firstLine) else addLayer(layer)
}

/** Hides every filled area and leaves thin roads and names over the satellite picture. */
private fun Style.overPicture() {
    layers.forEach { layer ->
        when (layer) {
            is LineLayer -> layer.setProperties(lineColor("#FFFFFF"), lineOpacity(if ("casing" in layer.id) 0f else 0.35f))
            is SymbolLayer -> layer.setProperties(textColor("#FFFFFF"), textHaloColor("rgba(0,0,0,0.75)"), textHaloWidth(1.4f))
            else -> layer.setProperties(visibility(Property.NONE))
        }
    }
    val tiles = TileSet("2.2.0", SATELLITE).apply {
        setMaxZoom(14f)
        attribution = "<a href=\"https://cloudless.eox.at\">EOxCloudless by EOX IT Services GmbH</a>"
    }
    addSource(RasterSource(PICTURE, tiles, 256))
    addLayerAt(RasterLayer(PICTURE, PICTURE).withProperties(rasterBrightnessMin(0.06f), rasterContrast(0.18f), rasterSaturation(0.15f)), 0)
}
