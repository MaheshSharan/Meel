package app.meel.core.map

import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GrowingTrackTest {
    private fun point(latitude: Double) = TrackPoint(0, latitude, 70.0, null, 0.0, 0, 0f)

    @Test
    fun `adds new points and keeps the ones it has`() {
        val track = GrowingTrack()
        val first = track.positions(listOf(point(1.0))).first()
        val grown = track.positions(listOf(point(1.0), point(2.0)))
        assertEquals(listOf(Position(1.0, 70.0), Position(2.0, 70.0)), grown)
        assertSame(first, grown.first())
    }

    @Test
    fun `starts again for another recording`() {
        val track = GrowingTrack()
        track.positions(listOf(point(1.0), point(2.0)))
        assertEquals(listOf(Position(5.0, 70.0)), track.positions(listOf(point(5.0))))
    }

    @Test
    fun `splits a long track only at whole parts`() {
        assertEquals(0, sealedPoints(500))
        assertEquals(500, sealedPoints(501))
        assertEquals(500, sealedPoints(1_000))
        assertEquals(1_000, sealedPoints(1_001))
    }
}
