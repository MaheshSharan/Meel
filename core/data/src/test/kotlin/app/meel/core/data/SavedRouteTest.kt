package app.meel.core.data

import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedRouteTest {
    @Test
    fun `positions survive packing to a centimetre or so`() {
        val way = listOf(Position(12.9716123, 77.5946456), Position(-33.8688197, -151.2092955))
        way.zip(way.packWay().unpackWay()).forEach { (before, after) ->
            assertEquals(before.latitude, after.latitude, 1e-7)
            assertEquals(before.longitude, after.longitude, 1e-7)
        }
    }

    @Test
    fun `keeps a point every five metres and always the last`() {
        val points = List(23) { TrackPoint(it * 1_000L, it / Geo.METERS_PER_DEGREE, 0.0, null, it.toDouble(), it * 1_000L, 1f) }
        val metres = points.thinned().map { (it.latitude * Geo.METERS_PER_DEGREE).toInt() }
        assertEquals(22, metres.last())
        assertEquals(points.size / 5 + 2, metres.size)
    }
}
