package app.meel.core.tracking

import kotlin.math.ceil
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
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
    internal const val LEAST_ROUTE_M = 25.0

    /** A poor but usable reading, as a saved point no longer says how good it was. */
    private const val LEAP_ACCURACY_M = 20f

    /** Further apart than this with no distance between them, two points are not joined by a way that was measured. */
    private const val BREAK_M = 50.0

    /** Goes up when the maths improves, so older recordings are computed again. */
    const val VERSION = 5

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

    /**
     * The climb of the splits adds up to the climb of the whole way, because one meter runs along all of it and each
     * split gets what it counted there. Starting afresh in every split would lose climbs that cross a boundary.
     */
    fun splits(points: List<TrackPoint>, splitM: Double, source: ClimbSource = ClimbSource.GPS): List<Split> {
        val result = mutableListOf<Split>()
        val climb = ClimbMeter(climbThreshold(source))
        points.firstOrNull()?.altitudeM?.let { climb.add(it.toDouble()) }
        var climbedM = 0.0
        var startMillis = 0L
        for ((a, b) in points.zipWithNext()) {
            // Over a break there is no climb.
            if (isBreak(a, b)) climb.restart()
            b.altitudeM?.let { climb.add(it.toDouble()) }
            while (b.distanceM >= (result.size + 1) * splitM) {
                val at = timeAt(a, b, (result.size + 1) * splitM)
                result += Split(result.size + 1, splitM, at - startMillis, climb.climbM - climbedM)
                startMillis = at
                climbedM = climb.climbM
            }
        }
        val last = points.lastOrNull() ?: return result
        val rest = last.distanceM - result.size * splitM
        if (rest >= 50) {
            result += Split(result.size + 1, rest, last.movingMillis - startMillis, climb.climbM - climbedM)
        } else if (result.isNotEmpty()) {
            // Too short for a row of its own.
            result[result.lastIndex] = result.last().let { it.copy(climbM = it.climbM + climb.climbM - climbedM) }
        }
        return result
    }

    /**
     * No distance was counted between these two although they lie apart: a jump further than anyone could have run,
     * or a stretch that was cut out or paused. Climb does not carry over it.
     */
    private fun isBreak(a: TrackPoint, b: TrackPoint): Boolean {
        if (a.distanceM != b.distanceM) return false
        val apartM = Geo.distance(a.latitude, a.longitude, b.latitude, b.longitude)
        return apartM > BREAK_M || isJump(apartM, (b.atMillis - a.atMillis) / 1_000.0, LEAP_ACCURACY_M)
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

    /**
     * The smallest rise that counts. Terrain heights are steady. GPS heights wobble, and so can those in an imported
     * file, which does not say where it has them from.
     */
    fun climbThreshold(source: ClimbSource) = if (source == ClimbSource.TERRAIN) 3.0 else 10.0

    fun climb(altitudes: List<Double>, source: ClimbSource): Double =
        ClimbMeter(climbThreshold(source)).apply { altitudes.forEach(::add) }.climbM

    /** The climb of a whole way, which is what its splits add up to. */
    fun climbAlong(points: List<TrackPoint>, source: ClimbSource): Double {
        val climb = ClimbMeter(climbThreshold(source))
        points.firstOrNull()?.altitudeM?.let { climb.add(it.toDouble()) }
        for ((a, b) in points.zipWithNext()) {
            if (isBreak(a, b)) climb.restart()
            b.altitudeM?.let { climb.add(it.toDouble()) }
        }
        return climb.climbM
    }

    private fun timeAt(a: TrackPoint, b: TrackPoint, distanceM: Double): Long {
        val gap = b.distanceM - a.distanceM
        val share = if (gap <= 0) 0.0 else ((distanceM - a.distanceM) / gap).coerceIn(0.0, 1.0)
        return a.movingMillis + ((b.movingMillis - a.movingMillis) * share).toLong()
    }
}
