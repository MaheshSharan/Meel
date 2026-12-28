package app.meel.core.map

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import app.meel.core.model.Format
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource
import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import app.meel.core.model.Units
import kotlin.math.ceil

/** The positions of a track that is still being recorded. Only points added since the last call are converted. */
class GrowingTrack {
    @Volatile
    private var positions = emptyList<Position>()

    fun positions(points: List<TrackPoint>): List<Position> {
        val known = positions
        val first = points.firstOrNull()
        val isSame = known.size <= points.size && known.firstOrNull()?.let { it.latitude == first?.latitude && it.longitude == first.longitude } != false
        val from = if (isSame) known.size else 0
        val added = points.subList(from, points.size).map { Position(it.latitude, it.longitude) }
        return (if (isSame) known + added else added).also { positions = it }
    }
}

/** Which map to draw. Set once for the whole app. */
@Immutable
class MapChoice(
    val source: MapSource = MapSource.OPEN,
    val look: MapLook = MapLook.STANDARD,
    val googleKey: String? = null,
    /** Null hides the map type button. */
    val onLook: ((MapLook) -> Unit)? = null,
    /** The person's own ArcGIS key for sharp satellite pictures on the open map. */
    val esriKey: String? = null,
    /** Saves or, with null, removes that key. Null hides the choice. */
    val onEsriKey: ((String?) -> Unit)? = null,
)

val LocalMapChoice = compositionLocalOf { MapChoice() }

/**
 * True while touch is locked. The map's own buttons are Android views, which a screen reader still reaches
 * when only the Compose content around the map is cleared, so the map has to hide them itself.
 */
val LocalMapLocked = compositionLocalOf { false }

/** A label on the route. */
data class MapMark(val position: Position, val text: String, val isStrong: Boolean = false)

/** Everything Meel draws on top of a map. */
@Immutable
data class MapContent(
    val track: List<Position> = emptyList(),
    /** One pace step for each [track] point, 0 is the slowest and [PACE_STEPS] - 1 the fastest. Empty draws one colour. */
    val paces: List<Int> = emptyList(),
    val marks: List<MapMark> = emptyList(),
    /** A way to follow, drawn under the track. */
    val route: List<Position> = emptyList(),
    /** Many tracks at once. Where they overlap the colour gets stronger. */
    val heat: List<List<Position>> = emptyList(),
    /** Puts a dot at the end of the track. */
    val isFinished: Boolean = false,
) {
    /** Stays the same while a track only grows or its labels change, and differs for another set of tracks or route. */
    internal val framing: Int get() = listOf(heat, route, track.firstOrNull()).hashCode()
}

const val PACE_STEPS = 5
private const val PACE_WINDOW = 7

private const val MOST_MARKS = 12

/** A label at every whole kilometre or mile. Long routes get fewer, evenly spaced, so they stay readable and few. */
fun distanceMarks(points: List<TrackPoint>, units: Units): List<MapMark> {
    val total = (points.lastOrNull()?.distanceM ?: return emptyList()) / units.splitM
    val step = listOf(1, 2, 5, 10, 20).firstOrNull { total / it <= MOST_MARKS } ?: (50 * ceil(total / (50 * MOST_MARKS)).toInt().coerceAtLeast(1))
    val marks = mutableListOf<MapMark>()
    var next = step
    for (point in points) {
        if (point.distanceM < next * units.splitM) continue
        marks += MapMark(Position(point.latitude, point.longitude), "$next ${Format.distanceUnit(units)}")
        while (point.distanceM >= next * units.splitM) next += step
    }
    return marks
}

/** Compares each part of a track with the rest of it: every pace step covers a fifth of the points. */
fun paceSteps(points: List<TrackPoint>): List<Int> {
    if (points.size < PACE_STEPS) return emptyList()
    val smooth = points.indices.map { i -> points.subList((i - PACE_WINDOW).coerceAtLeast(0), (i + PACE_WINDOW + 1).coerceAtMost(points.size)).map { it.speedMps }.average() }
    val sorted = smooth.sorted()
    val limits = List(PACE_STEPS - 1) { sorted[(it + 1) * sorted.size / PACE_STEPS] }
    return smooth.map { speed -> limits.count { speed > it } }
}
