package app.meel.core.tracking

import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.Fix
import app.meel.core.model.RunEvent
import app.meel.core.model.TrackPoint
import kotlin.math.exp
import kotlin.math.max

private const val AUTO_PAUSE_MILLIS = 4_000
private const val STILL_MPS = 0.4

/** After this long without a position, the speed of the next one says nothing about the time between. */
internal const val SIGNAL_GAP_MILLIS = 10_000L
private const val PACE_WINDOW_MILLIS = 15_000.0

/** The counter reports in bursts, so this long without a step means standing. */
internal const val STEPLESS_MILLIS = 12_000L

/** Above this GPS speed movement counts without steps, for a phone in a pushed stroller. */
private const val STEPLESS_MPS = 1.8f

// Below that speed movement counts without steps once it has held for this long, on readings too good to be drift.
private const val ROLLING_MILLIS = 10_000L
private const val ROLLING_MPS = 0.6f
private const val ROLLING_ACCURACY_M = 10f
private const val ROLLING_LEAST_M = 6.0

/** A restart after a kill takes seconds. A longer silence was not recorded, so it is not activity time. */
private const val MAX_GAP_MILLIS = 60_000L

/** The pause a run that is still going is missing: at the last moment it is known to have run. */
fun stopPoint(events: List<RunEvent>, fixes: List<Fix>, aliveMillis: Long, aliveSteps: Long?): RunEvent? {
    val last = events.lastOrNull()?.takeIf { it.isRunning } ?: return null
    val fix = fixes.lastOrNull()?.takeIf { it.atMillis > last.atMillis }
    val fixMillis = fix?.atMillis ?: last.atMillis
    // Indoors there is no position, so the steps saved with the last sign of life are the newest.
    val steps = aliveSteps?.takeIf { aliveMillis >= fixMillis } ?: fix?.stepCounter ?: last.stepCounter
    return RunEvent(maxOf(fixMillis, aliveMillis) + 1, false, steps)
}

/** The pause and resume that cut a dead stretch out of a run that was still going. Empty when there is none. */
fun interruption(
    events: List<RunEvent>,
    fixes: List<Fix>,
    aliveMillis: Long,
    aliveSteps: Long?,
    nowMillis: Long,
    stepCounter: Long?,
): List<RunEvent> {
    val stop = stopPoint(events, fixes, aliveMillis, aliveSteps) ?: return emptyList()
    if (nowMillis - stop.atMillis <= MAX_GAP_MILLIS) return emptyList()
    return listOf(stop, RunEvent(nowMillis, true, stepCounter))
}

data class RunSnapshot(
    val movingMillis: Long = 0,
    val distanceM: Double = 0.0,
    /** Speed averaged over about 15 seconds. */
    val speedMps: Double = 0.0,
    val climbM: Double = 0.0,
    val isAutoPaused: Boolean = false,
    val points: List<TrackPoint> = emptyList(),
)

/** Turns events and positions into distance and time. The same code runs live, after a crash and when a run is saved. */
class RunEngine(type: ActivityType, private val hasAutoPause: Boolean, private val isSmoothed: Boolean = false) {
    private val slowestMps = if (type == ActivityType.RUN) 1.0 else 0.5
    private val points = mutableListOf<TrackPoint>()
    private val climb = ClimbMeter(Analysis.climbThreshold(ClimbSource.GPS))
    private var filter = TrackFilter()
    private var previous: Fix? = null
    private var isRunning = false
    private var lastAtMillis = 0L
    private var movingMillis = 0L
    private var distanceM = 0.0
    private var speedMps = 0.0

    /** Sea level minus ellipsoid height, in metres. Null until a fix has carried both. */
    private var seaLevelOffsetM: Double? = null

    // Step counter readings of the last seconds, oldest first.
    private val counters = ArrayDeque<Pair<Long, Long>>()

    // The last seconds of positions that all report movement, oldest first.
    private val rolling = ArrayDeque<Fix>()

    // Time and distance since the person slowed down. Dropped if it turns out to be a stop.
    private var slowMillis = 0L
    private var slowDistanceM = 0.0

    private val isAutoPaused get() = slowMillis >= AUTO_PAUSE_MILLIS

    fun apply(event: RunEvent) {
        if (event.isRunning == isRunning) return
        if (isRunning && !isAutoPaused) movingMillis += slowMillis + event.atMillis - lastAtMillis
        isRunning = event.isRunning
        lastAtMillis = event.atMillis
        previous = null
        filter = TrackFilter()
        speedMps = 0.0
        counters.clear()
        rolling.clear()
        event.stepCounter?.let { counters.addLast(event.atMillis to it) }
        slowMillis = 0
        slowDistanceM = 0.0
    }

    fun add(raw: Fix) {
        if (!isRunning || raw.atMillis <= lastAtMillis) return
        val fix = (if (isSmoothed) raw else filter.accept(raw)) ?: return
        val dt = fix.atMillis - lastAtMillis
        val isStill = isStandingStill(raw)
        val speed = if (isStill) 0.0 else fix.speedMps?.toDouble() ?: 0.0
        val moved = previous?.let { Geo.distance(it.latitude, it.longitude, fix.latitude, fix.longitude) } ?: 0.0
        // A leap to a new place was not run, so it adds no distance and its height difference no climb.
        val isLeap = isJump(moved, dt / 1_000.0, raw.accuracyM)
        if (isLeap) climb.restart()
        // Over lost signal only the ground covered tells whether the person was moving, not the speed of the next fix.
        val isAfterGap = !isLeap && dt >= SIGNAL_GAP_MILLIS
        val isCoveredUnseen = isAfterGap && !isStill && moved / (dt / 1_000.0) >= slowestMps
        val isSlow = if (isAfterGap) !isCoveredUnseen else speed < slowestMps
        val step = if (isLeap || speed < STILL_MPS && !isCoveredUnseen) 0.0 else moved
        // The first fix has no speed yet, so it cannot start a pause.
        if (hasAutoPause && previous != null && isSlow) {
            slowMillis += dt
            slowDistanceM += step
        } else {
            if (!isAutoPaused) {
                movingMillis += slowMillis
                distanceM += slowDistanceM
            }
            slowMillis = 0
            slowDistanceM = 0.0
            movingMillis += dt
            distanceM += step
        }
        speedMps += (speed - speedMps) * (1 - exp(-dt / PACE_WINDOW_MILLIS))
        previous = fix
        lastAtMillis = fix.atMillis
        val altitude = heightOf(fix)
        altitude?.let(climb::add)
        points += TrackPoint(
            fix.atMillis, fix.latitude, fix.longitude, altitude?.toFloat(), distanceM, movingMillis, speed.toFloat(),
        )
    }

    /**
     * The height above sea level where the phone can tell it, else above the ellipsoid. The two lie up to about 100 m
     * apart and not every fix has the first, so one track must not switch between them.
     */
    private fun heightOf(fix: Fix): Double? {
        val ellipsoid = fix.altitudeM
        val seaLevel = fix.mslAltitudeM
        if (ellipsoid != null && seaLevel != null) {
            // What came before the first sea-level height is moved down or up to it.
            if (seaLevelOffsetM == null) shiftHeights(seaLevel - ellipsoid)
            seaLevelOffsetM = seaLevel - ellipsoid
        }
        return seaLevel ?: ellipsoid?.plus(seaLevelOffsetM ?: 0.0)
    }

    private fun shiftHeights(byM: Double) {
        climb.shift(byM)
        points.replaceAll { point -> point.copy(altitudeM = point.altitudeM?.plus(byM.toFloat())) }
    }

    /** GPS drifts by many metres indoors. No steps means that drift is not a route, unless the phone is clearly rolling. */
    private fun isStandingStill(raw: Fix): Boolean {
        val isRolling = isRolling(raw)
        val counter = raw.stepCounter ?: return false
        counters.addLast(raw.atMillis to counter)
        while (counters.size > 1 && counters[1].first <= raw.atMillis - STEPLESS_MILLIS) counters.removeFirst()
        return counters.first().second == counter && (raw.speedMps ?: 0f) < STEPLESS_MPS && !isRolling
    }

    /**
     * A stroller or a wheelchair moves the phone without a step. Unlike drift, that keeps reporting a speed on precise
     * readings, and the positions get as far as the speed says.
     */
    private fun isRolling(raw: Fix): Boolean {
        val last = rolling.lastOrNull()
        if (last != null && raw.atMillis - last.atMillis >= SIGNAL_GAP_MILLIS) rolling.clear()
        if ((raw.speedMps ?: 0f) < ROLLING_MPS || raw.accuracyM > ROLLING_ACCURACY_M) {
            rolling.clear()
            return false
        }
        rolling.addLast(raw)
        while (rolling.size > 1 && rolling[1].atMillis <= raw.atMillis - ROLLING_MILLIS) rolling.removeFirst()
        val first = rolling.first()
        val millis = raw.atMillis - first.atMillis
        if (millis < ROLLING_MILLIS) return false
        val reachM = rolling.sumOf { it.speedMps!!.toDouble() } / rolling.size * millis / 1_000.0
        return Geo.distance(first.latitude, first.longitude, raw.latitude, raw.longitude) >= max(ROLLING_LEAST_M, reachM / 2)
    }

    fun snapshot(nowMillis: Long): RunSnapshot {
        val ticking = if (isRunning && !isAutoPaused) slowMillis + (nowMillis - lastAtMillis).coerceAtLeast(0) else 0
        return RunSnapshot(movingMillis + ticking, distanceM, speedMps, climb.climbM, isAutoPaused, points.toList())
    }

    companion object {
        fun replay(
            type: ActivityType,
            hasAutoPause: Boolean,
            events: List<RunEvent>,
            fixes: List<Fix>,
            isSmoothed: Boolean = false,
        ): RunEngine {
            val engine = RunEngine(type, hasAutoPause, isSmoothed)
            var next = 0
            for (event in events) {
                while (next < fixes.size && fixes[next].atMillis <= event.atMillis) engine.add(fixes[next++])
                engine.apply(event)
            }
            while (next < fixes.size) engine.add(fixes[next++])
            return engine
        }
    }
}
