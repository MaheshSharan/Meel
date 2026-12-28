package app.meel.core.tracking

import app.meel.core.model.Position
import kotlin.math.cos
import kotlin.math.hypot

enum class RouteState { JOINING, ON, OFF }

/** Compares positions with a route the person wants to follow. */
class RouteGuide(private val route: List<Position>) {
    private var fixesAway = 0

    var state = RouteState.JOINING
        private set

    /** Until the route is reached for the first time nobody is off it. One stray position is not a wrong turn. */
    fun update(here: Position, accuracyM: Float): RouteState {
        if (accuracyM > WORST_ACCURACY_M || route.isEmpty()) return state
        val gap = gap(here)
        when {
            gap <= ON_M -> {
                fixesAway = 0
                state = RouteState.ON
            }
            gap > OFF_M && state == RouteState.ON -> if (++fixesAway >= FIXES_TO_ALERT) state = RouteState.OFF
            else -> fixesAway = 0
        }
        return state
    }

    /** Metres to the nearest stretch of the route. Flat maths is exact enough over such short distances. */
    fun gap(here: Position): Double {
        val east = Geo.METERS_PER_DEGREE * cos(Math.toRadians(here.latitude))
        fun x(p: Position) = Geo.wrapLongitude(p.longitude - here.longitude) * east
        fun y(p: Position) = (p.latitude - here.latitude) * Geo.METERS_PER_DEGREE
        if (route.size == 1) return hypot(x(route[0]), y(route[0]))
        var nearest = Double.MAX_VALUE
        for (i in 1 until route.size) {
            val ax = x(route[i - 1])
            val ay = y(route[i - 1])
            val dx = x(route[i]) - ax
            val dy = y(route[i]) - ay
            val length = dx * dx + dy * dy
            val share = if (length == 0.0) 0.0 else (-(ax * dx + ay * dy) / length).coerceIn(0.0, 1.0)
            nearest = minOf(nearest, hypot(ax + share * dx, ay + share * dy))
        }
        return nearest
    }

    private companion object {
        const val ON_M = 30.0
        const val OFF_M = 45.0
        const val WORST_ACCURACY_M = 35f
        const val FIXES_TO_ALERT = 4
    }
}
