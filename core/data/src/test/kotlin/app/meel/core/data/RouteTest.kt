package app.meel.core.data

import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    private val home = PrivacyZone(1, "Home", 12.9, 77.6, 200)

    /** A position every 100 m, heading north from home. */
    private val route = List(11) {
        TrackPoint(1_798_000_000_000 + it * 30_000, 12.9 + it * 100 / Geo.METERS_PER_DEGREE, 77.6, if (it == 3) null else 900f + it, it * 100.0, it * 30_000L, 3.3f)
    }

    @Test
    fun `a privacy zone cuts every point inside it`() {
        val shared = route.outside(listOf(home))
        assertTrue(shared.all { Geo.distance(it.latitude, it.longitude, home.latitude, home.longitude) > home.radiusM })
        assertEquals(route.last(), shared.last())
        assertEquals(route, route.outside(emptyList()))
    }

    @Test
    fun `a stored route comes back the same`() {
        val back = route.packPoints().unpackPoints()
        assertEquals(route.size, back.size)
        route.zip(back) { a, b ->
            assertEquals(a.atMillis, b.atMillis)
            assertEquals(a.latitude, b.latitude, 1e-7)
            assertEquals(a.longitude, b.longitude, 1e-7)
            assertEquals(a.distanceM, b.distanceM, 0.01)
            assertEquals(a.movingMillis, b.movingMillis)
        }
        assertNull(back[3].altitudeM)
    }
}
