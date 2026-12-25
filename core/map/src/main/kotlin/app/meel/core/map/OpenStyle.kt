package app.meel.core.map

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyValue
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

/** The look of the open map. */
internal object OpenStyle {
    fun url(isDark: Boolean) = if (isDark) DARK_STYLE else LIGHT_STYLE

    /** Plain ground without any map. The route and position can still be drawn on it with no signal. */
    fun bare(ground: Int): String {
        val color = "#%06X".format(ground and 0xFFFFFF)
        return """{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"$color"}}]}"""
    }

    suspend fun isReachable(isDark: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url(isDark)).openConnection() as HttpURLConnection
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
}

/** The stock night style is nearly black. This lifts roads, parks and names so they can be read on the move. */
internal fun Style.lift() {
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
