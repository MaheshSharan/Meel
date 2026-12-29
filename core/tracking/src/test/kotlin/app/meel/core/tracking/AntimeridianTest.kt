package app.meel.core.tracking

import app.meel.core.model.Fix
import app.meel.core.model.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LATITUDE = -16.8

/** Runs across the line in the Pacific where longitude 180 turns into -180. */
class AntimeridianTest {
    private val degreesPerMeter = 1 / (Geo.METERS_PER_DEGREE * kotlin.math.cos(Math.toRadians(LATITUDE)))

    /** [meters] east of a place 150 m short of the line. */
    private fun longitude(meters: Double) = Geo.wrapLongitude(180 + (meters - 150) * degreesPerMeter)

    @Test
    fun `a run across the line keeps its way`() {
        val filter = TrackFilter()
        val accepted = (0..100).map { s ->
            filter.accept(
                Fix(
                    s * 1_000L, s * 1_000_000_000L, LATITUDE, longitude(s * 3.0), 5f, null, null, null,
                    speedMps = 3f, speedAccuracyMps = 0.4f, bearingDeg = 90f, stepCounter = null,
                ),
            )!!
        }
        for (track in listOf(accepted, filter.smoothed())) {
            assertEquals(101, track.size)
            assertTrue(track.all { it.longitude >= -180 && it.longitude < 180 })
            track.forEachIndexed { s, fix -> assertEquals(0.0, Geo.distance(LATITUDE, longitude(s * 3.0), fix.latitude, fix.longitude), 3.0) }
        }
    }

    @Test
    fun `a route across the line is followed on both sides`() {
        val guide = RouteGuide(listOf(Position(LATITUDE, longitude(0.0)), Position(LATITUDE, longitude(300.0))))
        for (meters in listOf(10.0, 149.0, 151.0, 290.0)) assertEquals(0.0, guide.gap(Position(LATITUDE, longitude(meters))), 0.5)
    }
}
