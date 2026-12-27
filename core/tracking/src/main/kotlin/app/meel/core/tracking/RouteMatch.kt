package app.meel.core.tracking

import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import kotlin.math.abs

/** Finds out whether two recordings went the same way in the same direction. */
object RouteMatch {
    private const val SAMPLES = 40
    private const val LENGTH_SHARE = 0.08
    private const val AVERAGE_GAP_M = 45.0
    private const val WORST_GAP_M = 160.0

    /** A cheap first test that needs no route. */
    fun hasSimilarLength(aM: Double, bM: Double) = aM > 0 && bM > 0 && abs(aM - bM) <= maxOf(aM, bM) * LENGTH_SHARE

    fun isSameWay(a: List<TrackPoint>, b: List<TrackPoint>): Boolean {
        if (a.size < 2 || b.size < 2 || !hasSimilarLength(a.last().distanceM, b.last().distanceM)) return false
        val gaps = a.sampled().zip(b.sampled()) { p, q -> Geo.distance(p.latitude, p.longitude, q.latitude, q.longitude) }
        return gaps.average() <= AVERAGE_GAP_M && gaps.max() <= WORST_GAP_M
    }

    /** Places at equal shares of the way. */
    private fun List<TrackPoint>.sampled(): List<Position> {
        var next = 0
        return List(SAMPLES) { i ->
            val at = last().distanceM * i / (SAMPLES - 1)
            while (next < lastIndex && this[next].distanceM < at) next++
            Position(this[next].latitude, this[next].longitude)
        }
    }
}
