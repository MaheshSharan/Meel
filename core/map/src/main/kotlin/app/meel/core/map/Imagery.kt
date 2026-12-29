package app.meel.core.map

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** A satellite picture, the names its supplier asks to be shown and where they are explained. */
internal data class Imagery(val tiles: String, val credit: String, val link: String, val mostZoom: Float, val isSoft: Boolean)

/**
 * Sentinel-2 cloudless for 2016. The only worldwide year under CC BY 4.0, which allows any use.
 * Later years are for non-commercial use, and 2017 covers little beyond Europe. One pixel is 10 m.
 */
internal val FREE_IMAGERY = Imagery(
    tiles = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/GoogleMapsCompatible/{z}/{y}/{x}.jpg",
    credit = "Sentinel-2 cloudless 2016 by EOX (contains modified Copernicus Sentinel data 2016)",
    link = "<a href=\"https://cloudless.eox.at\">EOxCloudless by EOX IT Services GmbH</a>",
    mostZoom = 14f,
    isSoft = true,
)

/** Esri turned the key down. The message is Esri's own words. */
internal class EsriRefusal(message: String) : IOException(message)

/**
 * Esri's World Imagery, opened with the person's own ArcGIS key. A free account needs no billing and includes
 * 2 million tiles a month. Esri does not allow these tiles without a key.
 */
internal object EsriImagery {
    private const val SERVICE = "https://ibasemaps-api.arcgis.com/arcgis/rest/services/World_Imagery/MapServer"

    /** The picture service answers any key with a picture, so the key is checked against the styles service. */
    private const val CHECK = "https://basemapstyles-api.arcgis.com/arcgis/rest/services/styles/v2/styles/arcgis/imagery"
    private const val SUPPLIERS = "Esri, Vantor, Earthstar Geographics, and the GIS User Community"
    private const val MOST_CREDIT = 300

    /** A key can expire or be revoked while the app runs, so it is checked again after this long. */
    private const val TRUSTED_MILLIS = 3_600_000L
    private val opened = ConcurrentHashMap<String, Pair<Imagery, Long>>()

    /** The answer from a check that is still trusted, so there is nothing to wait for. */
    fun earlier(key: String): Imagery? = opened[key]?.takeIf { System.currentTimeMillis() - it.second < TRUSTED_MILLIS }?.first

    /** Fails with [EsriRefusal] when the key is wrong, expired or lacks the basemap privilege. */
    suspend fun open(key: String): Result<Imagery> = withContext(Dispatchers.IO) {
        earlier(key)?.let { return@withContext Result.success(it) }
        try {
            call("$CHECK?token=$key")
            val imagery = Imagery(
                "$SERVICE/tile/{z}/{y}/{x}?token=$key", "Powered by Esri · ${suppliers(key)}",
                "<a href=\"https://www.esri.com\">Powered by Esri</a>", mostZoom = 18f, isSoft = false,
            )
            opened[key] = imagery to System.currentTimeMillis()
            Result.success(imagery)
        } catch (e: IOException) {
            warn("check", e)
            Result.failure(e)
        } catch (e: JSONException) {
            warn("check", e)
            Result.failure(e)
        }
    }

    private fun suppliers(key: String): String = try {
        call("$SERVICE?f=json&token=$key").optString("copyrightText").removePrefix("Source: ").take(MOST_CREDIT).ifEmpty { SUPPLIERS }
    } catch (e: IOException) {
        warn("credit", e)
        SUPPLIERS
    } catch (e: JSONException) {
        warn("credit", e)
        SUPPLIERS
    }

    /** Esri reports an error inside the answer, sometimes with status 200. */
    private fun call(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            val isOk = connection.responseCode == 200
            val body = (if (isOk) connection.inputStream else connection.errorStream)?.bufferedReader()?.readText().orEmpty()
            val error = try {
                JSONObject(body).optJSONObject("error")
            } catch (e: JSONException) {
                if (isOk) throw e
                null
            }
            if (error != null) throw EsriRefusal("Esri: ${error.optString("message").take(200)}")
            if (!isOk) throw IOException("Esri: error ${connection.responseCode}")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    /** The type only: a message can hold the address, and with it the key. */
    private fun warn(what: String, e: Exception) {
        Log.w("EsriImagery", "Satellite $what failed: ${e.javaClass.simpleName}")
    }
}
