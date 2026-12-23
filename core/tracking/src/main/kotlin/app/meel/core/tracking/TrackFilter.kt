package app.meel.core.tracking

import app.meel.core.model.Fix
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private const val ACCELERATION = 0.7
private const val TOP_SPEED = 12.0
private const val WARM_UP_MILLIS = 60_000

/** Position and speed along one axis, with how uncertain they are. */
private data class Axis(val p: Double, val v: Double, val pp: Double, val pv: Double, val vv: Double) {
    fun predict(dt: Double): Axis {
        val q = ACCELERATION * ACCELERATION
        return Axis(
            p + v * dt,
            v,
            pp + dt * (2 * pv + dt * vv) + q * dt * dt * dt * dt / 4,
            pv + dt * vv + q * dt * dt * dt / 2,
            vv + q * dt * dt,
        )
    }

    fun measurePosition(z: Double, variance: Double): Axis {
        val k1 = pp / (pp + variance)
        val k2 = pv / (pp + variance)
        return Axis(p + k1 * (z - p), v + k2 * (z - p), (1 - k1) * pp, (1 - k1) * pv, vv - k2 * pv)
    }

    fun measureSpeed(z: Double, variance: Double): Axis {
        val k1 = pv / (vv + variance)
        val k2 = vv / (vv + variance)
        return Axis(p + k1 * (z - v), v + k2 * (z - v), pp - k1 * pv, (1 - k2) * pv, (1 - k2) * vv)
    }

    /** One backward step: corrects this state with what happened after it. */
    fun smoothed(next: Axis, dt: Double): Axis {
        val forecast = predict(dt)
        val det = forecast.pp * forecast.vv - forecast.pv * forecast.pv
        val a = pp + pv * dt
        val b = pv + vv * dt
        val dp = next.p - forecast.p
        val dv = next.v - forecast.v
        return copy(
            p = p + ((a * forecast.vv - pv * forecast.pv) * dp + (pv * forecast.pp - a * forecast.pv) * dv) / det,
            v = v + ((b * forecast.vv - vv * forecast.pv) * dp + (vv * forecast.pp - b * forecast.pv) * dv) / det,
        )
    }
}

/** Drops bad fixes and smooths the rest with a constant-speed Kalman filter that also uses GPS speed. */
internal class TrackFilter {
    private class Step(val fix: Fix, val x: Axis, val y: Axis)

    private val steps = mutableListOf<Step>()
    private var firstAtMillis: Long? = null
    private var rejected = 0
    private var originLat = 0.0
    private var originLon = 0.0
    private var lonScale = 1.0

    /** The filtered fix, or null when it was too poor to use. */
    fun accept(fix: Fix): Fix? {
        // Positions guessed from Wi-Fi and cell towers carry no speed. They wander while the phone lies still.
        if (fix.speedMps == null) return null
        val start = firstAtMillis ?: fix.atMillis.also { firstAtMillis = it }
        if (fix.accuracyM > if (fix.atMillis - start < WARM_UP_MILLIS) 30f else 20f) return null
        val last = steps.lastOrNull() ?: return begin(fix)
        val dt = (fix.atMillis - last.fix.atMillis) / 1_000.0
        if (dt <= 0) return null
        var x = last.x.predict(dt)
        var y = last.y.predict(dt)
        val zx = (fix.longitude - originLon) * lonScale
        val zy = (fix.latitude - originLat) * Geo.METERS_PER_DEGREE
        // A runner cannot jump. After three misses in a row the jump is believed.
        if (hypot(zx - last.x.p, zy - last.y.p) > TOP_SPEED * dt + 3 * fix.accuracyM && ++rejected < 3) return null
        rejected = 0
        val variance = fix.accuracyM.toDouble() * fix.accuracyM
        x = x.measurePosition(zx, variance)
        y = y.measurePosition(zy, variance)
        val speed = fix.speedMps
        val bearing = fix.bearingDeg
        if (speed != null && bearing != null) {
            val sigma = max(fix.speedAccuracyMps ?: 1f, 0.3f).toDouble()
            x = x.measureSpeed(speed * sin(Math.toRadians(bearing.toDouble())), sigma * sigma)
            y = y.measureSpeed(speed * cos(Math.toRadians(bearing.toDouble())), sigma * sigma)
        }
        return Step(fix, x, y).also { steps += it }.toFix()
    }

    /** The whole track again, each point corrected by the points after it. */
    fun smoothed(): List<Fix> {
        val result = steps.toMutableList()
        for (i in steps.size - 2 downTo 0) {
            val dt = (steps[i + 1].fix.atMillis - steps[i].fix.atMillis) / 1_000.0
            result[i] = Step(steps[i].fix, steps[i].x.smoothed(result[i + 1].x, dt), steps[i].y.smoothed(result[i + 1].y, dt))
        }
        return result.map { it.toFix() }
    }

    private fun begin(fix: Fix): Fix {
        originLat = fix.latitude
        originLon = fix.longitude
        lonScale = Geo.METERS_PER_DEGREE * cos(Math.toRadians(originLat))
        val variance = fix.accuracyM.toDouble() * fix.accuracyM
        val axis = Axis(0.0, 0.0, variance, 0.0, 9.0)
        steps += Step(fix, axis, axis)
        return fix
    }

    private fun Step.toFix() = fix.copy(
        latitude = originLat + y.p / Geo.METERS_PER_DEGREE,
        longitude = originLon + x.p / lonScale,
        speedMps = hypot(x.v, y.v).toFloat(),
    )
}
