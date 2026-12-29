package app.meel.core.map

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.tan

private const val TAG = "OfflineMaps"
private const val LEAST_ZOOM = 6
/** Street tiles end here, closer zooms are drawn from them. */
private const val MOST_ZOOM = 14

/** An area is saved once for each of these styles. */
internal fun stylesLeft(saved: List<String>) = listOf(LIGHT_STYLE, DARK_STYLE) - saved.toSet()

data class MapArea(val north: Double, val south: Double, val east: Double, val west: Double) {
    /** How many street tiles cover the area. */
    val tiles: Int
        get() = (LEAST_ZOOM..MOST_ZOOM).sumOf { zoom ->
            val scale = 1 shl zoom
            fun x(longitude: Double) = ((longitude + 180) / 360 * scale).toInt().coerceIn(0, scale - 1)
            fun y(latitude: Double) = ((1 - asinh(tan(Math.toRadians(latitude.coerceIn(-85.0, 85.0)))) / PI) / 2 * scale).toInt().coerceIn(0, scale - 1)
            ((x(east) - x(west) + 1).toLong() * (y(south) - y(north) + 1)).coerceAtMost(1_000_000).toInt()
        }

    val isSmallEnough get() = east > west && tiles <= OfflineMaps.MOST_TILES
}

/** One saved area. It is kept twice, for the light and the dark map, which share their tiles. */
data class OfflineArea(val group: Long, val name: String, val bytes: Long, val isComplete: Boolean)

sealed interface Download {
    data class Running(val share: Float) : Download
    data object Done : Download
    data object TooLarge : Download
    data object Failed : Download
}

/**
 * Street maps kept on the phone. OpenFreeMap allows up to 3,000 tiles and 50 MB for each download a person starts,
 * loaded the way MapLibre does it by default.
 */
class OfflineMaps(context: Context) {
    private val context = context.applicationContext

    private val manager by lazy {
        MapLibre.getInstance(this.context)
        OfflineManager.getInstance(this.context)
    }

    suspend fun areas(): List<OfflineArea> = withContext(Dispatchers.Main) {
        regions().mapNotNull { region -> region.label()?.let { Triple(it.first, it.second, region.status()) } }
            .groupBy { it.first }
            .map { (group, parts) ->
                // Shared tiles are counted in both parts, so the larger one is the honest size.
                OfflineArea(group, parts.first().second, parts.maxOf { it.third.completedResourceSize }, parts.size == 2 && parts.all { it.third.isComplete })
            }.sortedByDescending { it.group }
    }

    suspend fun delete(group: Long) = withContext(Dispatchers.Main) {
        regions().filter { it.label()?.first == group }.forEach { it.remove() }
    }

    /** A new area, known as [group]. Stops and removes it when the collector leaves before the end. */
    fun download(group: Long, name: String, area: MapArea): Flow<Download> {
        require(area.isSmallEnough) { "Area too large" }
        val label = JSONObject().put("group", group).put("name", name).toString().encodeToByteArray()
        return fetch(isNew = true) { Plan(label, LatLngBounds.from(area.north, area.east, area.south, area.west), emptyList()) }
    }

    /** Goes on with an area that was left unfinished, for example when the app was closed. What is there stays. */
    fun resume(group: Long): Flow<Download> = fetch(isNew = false) {
        val parts = regions().filter { it.label()?.first == group }
        val first = parts.firstOrNull() ?: throw IOException("Area is gone")
        val bounds = (first.definition as? OfflineTilePyramidRegionDefinition)?.bounds ?: throw IOException("Area without bounds")
        Plan(first.metadata, bounds, parts)
    }

    /** What an area is made of: its name, where it lies and the parts that already exist. */
    private class Plan(val label: ByteArray, val bounds: LatLngBounds, val parts: List<OfflineRegion>)

    private fun fetch(isNew: Boolean, plan: suspend () -> Plan): Flow<Download> = callbackFlow {
        val found = plan()
        val unfinished = found.parts.filterNot { it.status().isComplete }
        val missing = stylesLeft(found.parts.mapNotNull { (it.definition as? OfflineTilePyramidRegionDefinition)?.styleURL })
        val waiting = ArrayDeque<Any>(unfinished + missing)
        val started = mutableListOf<OfflineRegion>()
        var isDone = false

        fun end(result: Download) {
            isDone = result == Download.Done
            trySend(result)
            close()
        }

        fun next() {
            val part = waiting.removeFirstOrNull() ?: return end(Download.Done)

            fun start(region: OfflineRegion) {
                started += region
                val isFirst = (region.definition as? OfflineTilePyramidRegionDefinition)?.styleURL == LIGHT_STYLE
                region.setObserver(Watcher(isFirst, onShare = { trySend(Download.Running(it)) }, onNext = ::next, onEnd = ::end))
                region.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }

            if (part is OfflineRegion) return start(part)
            val definition = OfflineTilePyramidRegionDefinition(
                part as String, found.bounds, LEAST_ZOOM.toDouble(), MOST_ZOOM.toDouble(), context.resources.displayMetrics.density,
            )
            manager.createOfflineRegion(
                definition, found.label,
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) {
                        // Cancelled while Android was still creating it.
                        if (isClosedForSend) return offlineRegion.delete(Forget)
                        start(offlineRegion)
                    }

                    override fun onError(error: String) = end(Download.Failed)
                },
            )
        }
        next()
        awaitClose {
            started.forEach { region ->
                region.setObserver(null)
                region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                if (isNew && !isDone) region.delete(Forget)
            }
        }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.Main)

    /** The first part brings nearly everything, the second only its own style. */
    private class Watcher(
        private val first: Boolean, private val onShare: (Float) -> Unit, private val onNext: () -> Unit, private val onEnd: (Download) -> Unit,
    ) : OfflineRegion.OfflineRegionObserver {
        private var isOver = false

        override fun onStatusChanged(status: OfflineRegionStatus) {
            if (isOver) return
            val share = status.completedResourceCount / status.requiredResourceCount.coerceAtLeast(1).toFloat()
            onShare(if (first) share * 0.9f else 0.9f + share * 0.1f)
            isOver = true
            when {
                status.isComplete -> onNext()
                status.completedResourceSize > MOST_BYTES -> onEnd(Download.TooLarge)
                else -> isOver = false
            }
        }

        /** MapLibre tries again by itself. Without a signal the person can cancel. */
        override fun onError(error: OfflineRegionError) {
            Log.w(TAG, "Download trouble: ${error.reason}")
        }

        override fun mapboxTileCountLimitExceeded(limit: Long) {
            if (!isOver) onEnd(Download.TooLarge)
            isOver = true
        }
    }

    private object Forget : OfflineRegion.OfflineRegionDeleteCallback {
        override fun onDelete() = Unit

        override fun onError(error: String) {
            Log.w(TAG, "An unfinished area could not be removed")
        }
    }

    private suspend fun regions(): List<OfflineRegion> = suspendCancellableCoroutine { waiting ->
        manager.listOfflineRegions(
            object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) = waiting.resume(offlineRegions.orEmpty().toList())
                override fun onError(error: String) = waiting.resumeWithException(IOException("Saved areas could not be read"))
            },
        )
    }

    private fun OfflineRegion.label(): Pair<Long, String>? = try {
        JSONObject(metadata.decodeToString()).let { it.getLong("group") to it.getString("name") }
    } catch (e: JSONException) {
        Log.w(TAG, "Area without a name: ${e.javaClass.simpleName}")
        null
    }

    private suspend fun OfflineRegion.status(): OfflineRegionStatus = suspendCancellableCoroutine { waiting ->
        getStatus(
            object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) =
                    if (status != null) waiting.resume(status) else waiting.resumeWithException(IOException("Area without a state"))

                override fun onError(error: String?) = waiting.resumeWithException(IOException("Area could not be read"))
            },
        )
    }

    private suspend fun OfflineRegion.remove() = suspendCancellableCoroutine { waiting ->
        delete(
            object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() = waiting.resume(Unit)
                override fun onError(error: String) = waiting.resumeWithException(IOException("Area could not be removed"))
            },
        )
    }

    companion object {
        /** Below the allowed 3,000, because dense city tiles reach 50 MB long before that. */
        const val MOST_TILES = 1_200
        private const val MOST_BYTES = 50L * 1_024 * 1_024
    }
}
