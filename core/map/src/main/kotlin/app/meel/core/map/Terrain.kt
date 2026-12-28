package app.meel.core.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import app.meel.core.model.Position
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

private const val FINEST_ZOOM = 12

/** Heights from further out than this say too little about a single street. */
private const val COARSEST_ZOOM = 9
private const val TILE_SIZE = 512
private const val MAX_TILES = 40
private const val SMOOTHING = 15

/** Where a position falls on the height picture of the whole world at [zoom], in pixels. */
private fun pixel(position: Position, zoom: Int): Pair<Double, Double> {
    val scale = (1 shl zoom).toDouble() * TILE_SIZE
    val x = (position.longitude + 180) / 360 * scale - 0.5
    val y = (1 - asinh(tan(Math.toRadians(position.latitude))) / PI) / 2 * scale - 0.5
    return x to y
}

/**
 * The closest zoom at which the whole [track] needs no more than [MAX_TILES] tiles, or null when even the coarsest
 * needs more. Known before anything is loaded, so a long route does not load tiles only to give up.
 */
internal fun terrainZoom(track: List<Position>): Int? = (FINEST_ZOOM downTo COARSEST_ZOOM).firstOrNull { zoom ->
    val tiles = HashSet<Pair<Int, Int>>()
    track.all { position ->
        val (x, y) = pixel(position, zoom)
        // The four pixels around the position can lie on neighbouring tiles.
        for (px in 0..1) for (py in 0..1) tiles += Math.floorDiv(floor(x).toInt() + px, TILE_SIZE) to Math.floorDiv(floor(y).toInt() + py, TILE_SIZE)
        tiles.size <= MAX_TILES
    }
}

/** Ground heights from Mapterhorn's open terrain tiles. */
object Terrain {

    /** Height above sea level for each position, or null when offline or out of range. */
    suspend fun altitudes(track: List<Position>): List<Double>? = withContext(Dispatchers.IO) {
        val zoom = terrainZoom(track) ?: return@withContext null
        try {
            val tiles = mutableMapOf<Pair<Int, Int>, Bitmap>()
            val raw = track.map { position ->
                val (x, y) = pixel(position, zoom)
                val left = floor(x).toInt()
                val top = floor(y).toInt()
                fun height(px: Int, py: Int): Double {
                    val key = Math.floorDiv(px, TILE_SIZE) to Math.floorDiv(py, TILE_SIZE)
                    return tiles.getOrPut(key) { load(zoom, key.first, key.second) }.height(Math.floorMod(px, TILE_SIZE), Math.floorMod(py, TILE_SIZE))
                }
                val upper = mix(height(left, top), height(left + 1, top), x - left)
                val lower = mix(height(left, top + 1), height(left + 1, top + 1), x - left)
                mix(upper, lower, y - top)
            }
            // Trees and roofs are part of the data, so short bumps are averaged out.
            raw.indices.map { i -> raw.subList((i - SMOOTHING).coerceAtLeast(0), (i + SMOOTHING + 1).coerceAtMost(raw.size)).average() }
        } catch (e: IOException) {
            // The message can name the tile, which would give the place away.
            Log.w("Terrain", "No heights: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun load(zoom: Int, x: Int, y: Int): Bitmap {
        val connection = URL("https://tiles.mapterhorn.com/$zoom/$x/$y.webp").openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Meel Android")
        try {
            return BitmapFactory.decodeStream(connection.inputStream) ?: throw IOException("Unreadable tile")
        } finally {
            connection.disconnect()
        }
    }

    /** Terrarium encoding. */
    private fun Bitmap.height(x: Int, y: Int): Double {
        val pixel = getPixel(x, y)
        return (pixel shr 16 and 255) * 256.0 + (pixel shr 8 and 255) + (pixel and 255) / 256.0 - 32_768
    }

    private fun mix(a: Double, b: Double, share: Double) = a + (b - a) * share
}
