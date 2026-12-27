package app.meel.core.map

import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import app.meel.core.model.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapContentTest {
    private fun run(meters: Int, speed: (Int) -> Float = { 3f }) =
        List(meters / 10 + 1) { TrackPoint(it * 3_000L, 12.0 + it * 1e-4, 77.0, null, it * 10.0, it * 3_000L, speed(it)) }

    @Test
    fun `marks every kilometre of a short run`() {
        assertEquals(listOf("1 km", "2 km", "3 km"), distanceMarks(run(3_400), Units.METRIC).map { it.text })
    }

    @Test
    fun `marks fewer places on a long run`() {
        assertEquals(listOf("2 km", "4 km", "6 km", "8 km", "10 km", "12 km", "14 km", "16 km", "18 km", "20 km"), distanceMarks(run(21_000), Units.METRIC).map { it.text })
    }

    @Test
    fun `a gap over several kilometres leaves one mark`() {
        val points = listOf(run(500).first(), run(500).last(), TrackPoint(9_000, 12.5, 77.0, null, 3_600.0, 9_000, 3f))
        assertEquals(listOf("1 km"), distanceMarks(points, Units.METRIC).map { it.text })
    }

    @Test
    fun `no points give no marks`() = assertTrue(distanceMarks(emptyList(), Units.METRIC).isEmpty())

    @Test
    fun `faster parts get higher pace steps`() {
        val steps = paceSteps(run(5_000) { it / 100f })
        assertEquals(0, steps.first())
        assertEquals(PACE_STEPS - 1, steps.last())
        assertEquals(steps.sorted(), steps)
    }

    @Test
    fun `an even pace has one step`() = assertEquals(1, paceSteps(run(1_000)).distinct().size)

    @Test
    fun `parts of a track share their ends`() {
        val track = List(6) { Position(it.toDouble(), 0.0) }
        val parts = trackParts(track, listOf(0, 0, 0, 3, 3, 1))
        assertEquals(listOf(0, 3, 1), parts.map { it.second })
        assertEquals(track.first(), parts.first().first.first())
        assertEquals(track.last(), parts.last().first.last())
        parts.zipWithNext { a, b -> assertEquals(a.first.last(), b.first.first()) }
    }

    @Test
    fun `without paces a track stays whole`() = assertEquals(1, trackParts(List(4) { Position(it.toDouble(), 0.0) }, emptyList()).size)

    @Test
    fun `a town fits offline and a country does not`() {
        assertTrue(MapArea(north = 13.02, south = 12.92, east = 77.65, west = 77.55).isSmallEnough)
        assertFalse(MapArea(north = 30.0, south = 10.0, east = 88.0, west = 70.0).isSmallEnough)
    }
}
