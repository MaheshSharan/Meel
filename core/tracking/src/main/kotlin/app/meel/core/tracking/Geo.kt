package app.meel.core.tracking

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    const val METERS_PER_DEGREE = 111_195.08

    /**
     * The same angle from -180 up to 180. For a difference of longitudes it is the short way round, also across the
     * line in the Pacific where 180 turns into -180.
     */
    fun wrapLongitude(degrees: Double): Double = if (degrees >= -180 && degrees < 180) degrees else (degrees + 180).mod(360.0) - 180

    fun distance(latA: Double, lonA: Double, latB: Double, lonB: Double): Double {
        val dLat = Math.toRadians(latB - latA)
        val dLon = Math.toRadians(lonB - lonA)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(latA)) * cos(Math.toRadians(latB)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_008.8 * asin(sqrt(h.coerceAtMost(1.0)))
    }
}
