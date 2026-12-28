package app.meel.core.tracking

import app.meel.core.model.Activity
import app.meel.core.model.ClimbSource
import app.meel.core.model.Cut
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.TrackPoint

/** What stays of an activity as one activity of its own. Its id is the time it starts at. */
class Piece(val activity: Activity, val points: List<TrackPoint>, val laps: List<Lap>, val heart: List<HeartSample>)

object Cutting {
    /** What [cut] leaves, the earliest first. Empty when it takes nothing away or would leave something too short to be a route. */
    fun apply(cut: Cut, activity: Activity, points: List<TrackPoint>, laps: List<Lap>, heart: List<HeartSample>): List<Piece> {
        val kept = stretches(cut, points.lastIndex)
        val pieces = kept.map { piece(it, activity, points, laps, heart) }
        return pieces.takeIf { all -> all.all { it.points.size > 1 && it.activity.distanceM >= Analysis.LEAST_ROUTE_M } }.orEmpty()
    }

    /** For each part that stays, the stretches of points it is made of. */
    private fun stretches(cut: Cut, last: Int): List<List<IntRange>> = when (cut) {
        is Cut.Trim -> if (cut.from >= 0 && cut.to <= last && cut.from < cut.to && (cut.from > 0 || cut.to < last)) {
            listOf(listOf(cut.from..cut.to))
        } else {
            emptyList()
        }
        is Cut.Crop -> if (cut.from > 0 && cut.to < last && cut.from < cut.to) listOf(listOf(0..cut.from, cut.to..last)) else emptyList()
        is Cut.Split -> if (cut.at in 1..<last) listOf(listOf(0..cut.at), listOf(cut.at..last)) else emptyList()
    }

    /**
     * Joins the [kept] stretches, counting distance and time only inside them. A stretch that reaches an end of the
     * activity also takes what was measured before the first point or after the last.
     */
    private fun piece(kept: List<IntRange>, activity: Activity, points: List<TrackPoint>, laps: List<Lap>, heart: List<HeartSample>): Piece {
        val way = mutableListOf<TrackPoint>()
        val beats = mutableListOf<HeartSample>()
        var lap: Lap? = null
        val newLaps = mutableListOf<Lap>()
        var distanceM = 0.0
        var movingMillis = 0L
        for (range in kept) {
            val first = points[range.first]
            val last = points[range.last]
            val isHead = range.first == 0
            val isTail = range.last == points.lastIndex
            val fromM = if (isHead) 0.0 else first.distanceM
            val fromMillis = if (isHead) 0L else first.movingMillis
            val toM = if (isTail) activity.distanceM else last.distanceM
            val toMillis = if (isTail) activity.movingMillis else last.movingMillis
            for (i in range) {
                val point = points[i]
                way += point.copy(distanceM = point.distanceM - fromM + distanceM, movingMillis = point.movingMillis - fromMillis + movingMillis)
            }
            laps.filter { it.totalMillis in (fromMillis + 1)..toMillis }.forEach {
                lap = Lap.after(lap, it.totalMillis - fromMillis + movingMillis, it.distanceM - fromM + distanceM).also(newLaps::add)
            }
            val since = if (isHead) activity.startedAtMillis else first.atMillis
            val until = if (isTail) activity.endedAtMillis else last.atMillis
            // A reading at the point where two parts meet belongs to the earlier one only.
            heart.filterTo(beats) { (if (isHead) it.atMillis >= since else it.atMillis > since) && it.atMillis <= until }
            distanceM += toM - fromM
            movingMillis += toMillis - fromMillis
        }
        val head = kept.first().first
        val tail = kept.last().last
        val source = activity.climbSource
        val part = activity.copy(
            id = if (head == 0) activity.startedAtMillis else points[head].atMillis,
            endedAtMillis = if (tail == points.lastIndex) activity.endedAtMillis else points[tail].atMillis,
            distanceM = distanceM,
            movingMillis = movingMillis,
            climbM = if (source == ClimbSource.NONE || way.none { it.altitudeM != null }) null else Analysis.climbAlong(way, source),
            // Steps were counted for the whole activity and cannot be shared out.
            steps = null,
            averageHeart = HeartRate.average(beats),
            maxHeart = beats.maxOfOrNull { it.bpm },
        )
        return Piece(part, way, newLaps, beats)
    }
}
