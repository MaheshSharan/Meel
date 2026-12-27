package app.meel.core.tracking

import kotlin.math.ceil
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.RunEvent
import app.meel.core.model.Split
import app.meel.core.model.TrackPoint

/** Adds up climbs, ignoring wobbles smaller than [thresholdM]. */
class ClimbMeter(private val thresholdM: Double) {
    private var base: Double? = null
    var climbM = 0.0
        private set

    /** The next height is compared with nothing before it. */
    fun restart() {
        base = null
    }

    /** The heights to come are measured from a level [byM] higher, which is no climb. */
    fun shift(byM: Double) {
        base = base?.plus(byM)
    }

    fun add(altitudeM: Double) {
        val from = base
        if (from == null || altitudeM < from) {
            base = altitudeM
        } else if (altitudeM - from >= thresholdM) {
            climbM += altitudeM - from
            base = altitudeM
        }
    }
}

class FinishedRun(val snapshot: RunSnapshot, val steps: Long?)

object Analysis {
    /** Distances with a personal best, in metres. */
    val BEST_DISTANCES = listOf(400, 1_000, 1_609, 3_000, 5_000, 10_000, 21_097, 42_195)

    /** More split rows than this would be too many to draw, or to read. */
    private const val MOST_SPLITS = 200

    /** Shorter than this is GPS noise, not a route. */
    private const val LEAST_ROUTE_M = 25.0

    /** Goes up when the maths improves, so older recordings are computed again. */
    const val VERSION = 4

    /** Recomputes a run from its raw log with full smoothing. The last event must be the finish. */
    fun finish(type: ActivityType, hasAutoPause: Boolean, events: List<RunEvent>, rawFixes: List<Fix>): FinishedRun {
        val stretches = events.zipWithNext().filter { (from, to) -> from.isRunning && !to.isRunning }
        val fixes = rawFixes.withLaterSteps()
        val smoothed = stretches.flatMap { (from, to) ->
            val filter = TrackFilter()
            fixes.forEach { if (it.atMillis > from.atMillis && it.atMillis <= to.atMillis) filter.accept(it) }
            filter.smoothed()
        }
        val engine = RunEngine.replay(type, hasAutoPause, events, smoothed, isSmoothed = true)
        val steps = stretches.mapNotNull { (from, to) ->
            val start = from.stepCounter
            val end = to.stepCounter
            if (start != null && end != null && end >= start) end - start else null
        }
        val run = engine.snapshot(events.last().atMillis)
        val real = if (run.distanceM < LEAST_ROUTE_M) run.copy(distanceM = 0.0, climbM = 0.0, points = emptyList()) else run
        return FinishedRun(real, steps.takeIf { it.isNotEmpty() }?.sum())
    }

    /** Afterwards the coming steps are known too, so each fix looks as far ahead as back and no first metres are lost. */
    private fun List<Fix>.withLaterSteps(): List<Fix> {
        var ahead = 0
        return map { fix ->
            while (ahead + 1 < size && this[ahead + 1].atMillis <= fix.atMillis + STEPLESS_MILLIS / 2) ahead++
            fix.copy(stepCounter = this[ahead].stepCounter ?: fix.stepCounter)
        }
    }

    /** What one split covers: one [unitM], or several on a way so long that there would be too many rows. */
    fun splitLength(distanceM: Double, unitM: Double) = unitM * ceil(distanceM / unitM / MOST_SPLITS).coerceAtLeast(1.0)

    fun splits(points: List<TrackPoint>, splitM: Double): List<Split> {
        val result = mutableListOf<Split>()
        var climb = ClimbMeter(TERRAIN_THRESHOLD_M)
        var startMillis = 0L
        for ((a, b) in points.zipWithNext()) {
            b.altitudeM?.let { climb.add(it.toDouble()) }
            while (b.distanceM >= (result.size + 1) * splitM) {
                val at = timeAt(a, b, (result.size + 1) * splitM)
                result += Split(result.size + 1, splitM, at - startMillis, climb.climbM)
                startMillis = at
                climb = ClimbMeter(TERRAIN_THRESHOLD_M)
                b.altitudeM?.let { climb.add(it.toDouble()) }
            }
        }
        val last = points.lastOrNull() ?: return result
        val rest = last.distanceM - result.size * splitM
        if (rest >= 50) result += Split(result.size + 1, rest, last.movingMillis - startMillis, climb.climbM)
        return result
    }

    /** Fastest moving time over [distanceM] anywhere in the run, or null when the run is shorter. */
    fun fastest(points: List<TrackPoint>, distanceM: Int): Long? {
        var start = 0
        var best: Long? = null
        for (end in points) {
            val from = end.distanceM - distanceM
            if (from < points[0].distanceM) continue
            while (points[start + 1].distanceM <= from) start++
            val millis = end.movingMillis - timeAt(points[start], points[start + 1], from)
            if (best == null || millis < best) best = millis
        }
        return best
    }

    /** Climb over terrain heights, which are steadier than GPS heights. */
    fun climb(altitudes: List<Double>): Double = ClimbMeter(TERRAIN_THRESHOLD_M).apply { altitudes.forEach(::add) }.climbM

    private fun timeAt(a: TrackPoint, b: TrackPoint, distanceM: Double): Long {
        val gap = b.distanceM - a.distanceM
        val share = if (gap <= 0) 0.0 else ((distanceM - a.distanceM) / gap).coerceIn(0.0, 1.0)
        return a.movingMillis + ((b.movingMillis - a.movingMillis) * share).toLong()
    }

    private const val TERRAIN_THRESHOLD_M = 3.0
}
