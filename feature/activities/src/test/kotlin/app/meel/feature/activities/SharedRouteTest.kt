package app.meel.feature.activities

import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedRouteTest {
    /** A position every 100 m heading north, ten seconds apart. */
    private val points = List(11) { TrackPoint(it * 10_000L, 12.9 + it * 100 / Geo.METERS_PER_DEGREE, 77.6, null, it * 100.0, it * 10_000L, 10f) }

    private fun zoneAt(index: Int) = PrivacyZone(index.toLong(), "Zone", points[index].latitude, 77.6, 50)

    @Test
    fun `no line crosses a zone, however quickly it was passed`() {
        val route = sharedRoute(points, listOf(zoneAt(5)))

        assertEquals(listOf(points.subList(0, 5), points.subList(6, 11)), route.pieces)
    }

    @Test
    fun `a pause splits the line too`() {
        val paused = points.mapIndexed { i, point -> if (i < 5) point else point.copy(atMillis = point.atMillis + 120_000) }

        assertEquals(2, sharedRoute(paused, emptyList()).pieces.size)
    }

    @Test
    fun `the note says only what the zones really do`() {
        assertEquals(RoutePrivacy.UNCOVERED, sharedRoute(points, emptyList()).privacy)
        assertEquals(RoutePrivacy.UNCOVERED, sharedRoute(points, listOf(zoneAt(0).copy(latitude = 0.0))).privacy)
        assertEquals(RoutePrivacy.END_SHOWN, sharedRoute(points, listOf(zoneAt(0))).privacy)
        assertEquals(RoutePrivacy.CUT, sharedRoute(points, listOf(zoneAt(0), zoneAt(10))).privacy)
        assertEquals(RoutePrivacy.ALL_HIDDEN, sharedRoute(points, listOf(zoneAt(5).copy(radiusM = 600))).privacy)
        assertEquals(RoutePrivacy.NO_ROUTE, sharedRoute(emptyList(), listOf(zoneAt(0))).privacy)
    }
}
