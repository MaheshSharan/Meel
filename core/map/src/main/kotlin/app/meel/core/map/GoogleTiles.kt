package app.meel.core.map

import android.util.Log
import app.meel.core.model.MapLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Google answered and said no. The message is Google's own words. */
internal class GoogleRefusal(message: String) : IOException(message)

internal const val GOOGLE_UNREACHED = "Google Maps could not be reached. Check your connection."

/** A refusal keeps Google's words. Anything else, such as no signal, gets plain ones instead of the network's. */
internal fun googleFailure(cause: Exception): IOException = cause as? GoogleRefusal ?: IOException(GOOGLE_UNREACHED, cause)

/** Google's keys hold only these characters. */
internal fun isPlausibleGoogleKey(key: String) = Regex("[A-Za-z0-9_-]{20,200}").matches(key)

/** Google counts zoom levels for 256 px tiles, which is one more than the map's camera does. */
internal fun tileZoom(cameraZoom: Double) = (cameraZoom + 1).roundToInt().coerceIn(0, 22)

private fun encoded(value: String) = URLEncoder.encode(value, "UTF-8")

/** Google's map tiles, opened with the person's own key. Google allows 100,000 tiles a month for free. */
object GoogleTiles {
    class Session internal constructor(internal val key: String, internal val token: String, private val expiresAtSeconds: Long) {
        internal val isFresh get() = expiresAtSeconds - 3_600 > System.currentTimeMillis() / 1_000

        /** A map style with this one picture layer. */
        internal val style: String
            get() = JSONObject()
                .put("version", 8)
                .put(
                    "sources",
                    JSONObject().put(
                        "google",
                        // Volatile keeps the pictures out of the disk cache, which would still show them after they have expired.
                        JSONObject().put("type", "raster").put("tileSize", 256).put("maxzoom", 22).put("volatile", true)
                            .put("tiles", JSONArray().put("$TILES/2dtiles/{z}/{x}/{y}?session=${encoded(token)}&key=${encoded(key)}")),
                    ),
                )
                .put("layers", JSONArray().put(JSONObject().put("id", "google").put("type", "raster").put("source", "google")))
                .toString()
    }

    private const val HOST = "https://tile.googleapis.com"
    private const val TILES = "$HOST/v1"
    private val sessions = ConcurrentHashMap<List<Any>, Session>()

    /** Two maps opening at once must not each start a session. */
    private val opening = Mutex()

    /** A session opened before that still holds, so there is nothing to wait for. */
    fun earlier(key: String, look: MapLook, isDark: Boolean): Session? = sessions[id(key, look, isDark)]?.takeIf { it.isFresh }

    private fun id(key: String, look: MapLook, isDark: Boolean) = listOf(key, look, isDark && look == MapLook.STANDARD)

    /** Fails with Google's own words when the key is wrong or the Map Tiles API is off, otherwise with [GOOGLE_UNREACHED]. */
    suspend fun open(key: String, look: MapLook, isDark: Boolean): Result<Session> = withContext(Dispatchers.IO) {
        if (!isPlausibleGoogleKey(key)) return@withContext Result.failure(GoogleRefusal("Google: this does not look like an API key."))
        opening.withLock {
            earlier(key, look, isDark)?.let { Result.success(it) } ?: create(key, look, isDark)
        }
    }

    private fun create(key: String, look: MapLook, isDark: Boolean): Result<Session> {
        val isNight = isDark && look == MapLook.STANDARD
        val locale = Locale.getDefault()
        val request = JSONObject()
            .put("mapType", if (look == MapLook.STANDARD) "roadmap" else look.name.lowercase())
            .put("language", locale.toLanguageTag())
            .put("region", locale.country.ifEmpty { "US" })
            .put("scale", "scaleFactor2x")
            .put("highDpi", true)
        // Roads and names on top of satellite and terrain pictures.
        if (look != MapLook.STANDARD) request.put("layerTypes", JSONArray().put("layerRoadmap"))
        if (isNight) request.put("styles", JSONArray(NIGHT))
        return try {
            val answer = call("$TILES/createSession?key=${encoded(key)}", request.toString())
            val session = Session(key, answer.getString("session"), answer.getString("expiry").toLong())
            sessions[id(key, look, isDark)] = session
            Result.success(session)
        } catch (e: IOException) {
            warn("session", e)
            Result.failure(googleFailure(e))
        } catch (e: JSONException) {
            warn("session", e)
            Result.failure(googleFailure(e))
        }
    }

    /** Google requires the names of its picture suppliers for the visible area. */
    internal suspend fun copyright(session: Session, area: LatLngBounds, zoom: Double): String? = withContext(Dispatchers.IO) {
        try {
            call(
                "$HOST/tile/v1/viewport?session=${encoded(session.token)}&key=${encoded(session.key)}&zoom=${tileZoom(zoom)}" +
                    "&north=${area.latitudeNorth}&south=${area.latitudeSouth}&east=${area.longitudeEast}&west=${area.longitudeWest}",
            ).optString("copyright").takeIf { it.isNotEmpty() }
        } catch (e: IOException) {
            warn("copyright", e)
            null
        } catch (e: JSONException) {
            warn("copyright", e)
            null
        }
    }

    /** The type only: a message can hold the address, and with it the key. */
    private fun warn(what: String, e: Exception) {
        Log.w("GoogleTiles", "Request for $what failed: ${e.javaClass.simpleName}")
    }

    private fun call(address: String, body: String? = null): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.encodeToByteArray()) }
            }
            if (connection.responseCode == 200) return JSONObject(connection.inputStream.bufferedReader().readText())
            val answer = connection.errorStream?.bufferedReader()?.readText().orEmpty()
            val reason = try {
                JSONObject(answer).getJSONObject("error").getString("message")
            } catch (_: JSONException) {
                "error ${connection.responseCode}"
            }
            throw GoogleRefusal("Google: ${reason.take(200)}")
        } finally {
            connection.disconnect()
        }
    }

    private const val NIGHT = """[
        {"stylers":[{"saturation":-100}]},
        {"elementType":"geometry","stylers":[{"color":"#1b1d21"}]},
        {"elementType":"labels.text.fill","stylers":[{"color":"#a3a8b2"}]},
        {"elementType":"labels.text.stroke","stylers":[{"color":"#15171b"}]},
        {"featureType":"poi","elementType":"labels.icon","stylers":[{"visibility":"off"}]},
        {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#1c2a21"}]},
        {"featureType":"road","elementType":"geometry","stylers":[{"color":"#363a42"}]},
        {"featureType":"road.arterial","elementType":"geometry","stylers":[{"color":"#434852"}]},
        {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#525864"}]},
        {"featureType":"water","elementType":"geometry","stylers":[{"color":"#14222f"}]}
    ]"""
}
