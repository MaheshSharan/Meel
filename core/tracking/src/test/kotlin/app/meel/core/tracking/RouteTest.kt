package app.meel.core.tracking

import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    private val metre = 1 / Geo.METERS_PER_DEGREE

    /** Straight north from the equator, a point every 100 m. */
    private val route = List(11) { Position(it * 100 * metre, 0.0) }

    private fun track(points: Int, stepM: Double, eastM: Double = 0.0) =
        List(points) { TrackPoint(it * 1_000L, it * stepM * metre, eastM * metre, null, it * stepM, it * 1_000L, 1f) }

    @Test
    fun `measures the gap between route points too`() = assertEquals(20.0, RouteGuide(route).gap(Position(150 * metre, 20 * metre)), 0.1)

    @Test
    fun `warns only after the route was reached and several positions are away`() {
        val guide = RouteGuide(route)
        val away = Position(300 * metre, 80 * metre)
        repeat(6) { assertEquals(RouteState.JOINING, guide.update(away, 5f)) }
        assertEquals(RouteState.ON, guide.update(Position(300 * metre, 10 * metre), 5f))
        repeat(3) { assertEquals(RouteState.ON, guide.update(away, 5f)) }
        assertEquals("a weak position says nothing", RouteState.ON, guide.update(away, 60f))
        assertEquals(RouteState.OFF, guide.update(away, 5f))
        assertEquals("between the limits nothing changes", RouteState.OFF, guide.update(Position(300 * metre, 38 * metre), 5f))
        assertEquals(RouteState.ON, guide.update(Position(300 * metre, 10 * metre), 5f))
    }

    @Test
    fun `matches the same way but not the way back, another street or another length`() {
        val run = track(200, 5.0)
        val end = run.last().distanceM
        assertTrue(RouteMatch.isSameWay(run, track(100, 10.0, eastM = 15.0)))
        assertFalse(RouteMatch.isSameWay(run, run.reversed().map { it.copy(distanceM = end - it.distanceM) }))
        assertFalse(RouteMatch.isSameWay(run, track(200, 5.0, eastM = 100.0)))
        assertFalse(RouteMatch.isSameWay(run, track(150, 5.0)))
    }
}
