package app.meel.feature.activities

import app.meel.core.map.paceSteps
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Position
import app.meel.core.model.TrackPoint

private const val CHART_POINTS = 45

/** A pace slower than this is standing about and would flatten the rest of the chart. */
private const val SLOWEST_MILLIS_PER_M = 1_800.0

/** What was measured along the way, prepared once for the map and the charts. */
class Trace(val points: List<TrackPoint>, val heart: List<HeartSample>, val laps: List<Lap>) {
    val track = points.map { Position(it.latitude, it.longitude) }
    val paces = paceSteps(points)
    val lengthM = points.lastOrNull()?.distanceM ?: 0.0

    /** Moving milliseconds per metre for equal stretches of the way. */
    val paceAlong: List<Float> = if (lengthM <= 0) emptyList() else {
        alongDistance(points, CHART_POINTS) { it.movingMillis.toDouble() }.zipWithNext { from, to ->
            ((to - from) / (lengthM / CHART_POINTS)).coerceIn(0.0, SLOWEST_MILLIS_PER_M).toFloat()
        }
    }

    /** Height in metres at equal stretches of the way. */
    val heights: List<Float> = points.filter { it.altitudeM != null }.let { known ->
        if (known.size < 2 || lengthM <= 0) emptyList() else alongDistance(known, CHART_POINTS) { it.altitudeM!!.toDouble() }.map { it.toFloat() }
    }

    private val shares = if (heart.isEmpty()) emptyList() else heart.chunked((heart.size / CHART_POINTS).coerceAtLeast(1))

    /** Heart rate in equal shares of the readings. */
    val beats: List<Float> = shares.map { part -> part.map { it.bpm }.average().toFloat() }

    /** When each of [beats] was read, in milliseconds after the first reading. Pauses leave gaps here. */
    val beatTimes: List<Long> = shares.map { part -> part[part.size / 2].atMillis - heart.first().atMillis }
}

/** [value] read at [steps] + 1 places spread evenly over the distance, in proportion between two points. */
internal fun alongDistance(points: List<TrackPoint>, steps: Int, value: (TrackPoint) -> Double): List<Double> {
    val length = points.last().distanceM
    var next = 1
    return List(steps + 1) { i ->
        val at = length * i / steps
        while (next < points.lastIndex && points[next].distanceM < at) next++
        val a = points[next - 1]
        val b = points[next]
        val gap = b.distanceM - a.distanceM
        val share = if (gap <= 0) 0.0 else ((at - a.distanceM) / gap).coerceIn(0.0, 1.0)
        value(a) + (value(b) - value(a)) * share
    }
}
