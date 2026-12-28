package app.meel.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAreaTest {
    /** A strip one tile high that reaches [columns] of the closest street tiles east of the first one. */
    private fun strip(columns: Int) = MapArea(north = 10.0, south = 10.0, east = (columns + 0.5) * 360 / 16_384, west = 0.0)

    @Test
    fun `an area of exactly the most tiles fits`() {
        assertEquals(OfflineMaps.MOST_TILES, strip(599).tiles)
        assertTrue(strip(599).isSmallEnough)
    }

    @Test
    fun `one more column of tiles is too much`() {
        assertEquals(1_204, strip(600).tiles)
        assertFalse(strip(600).isSmallEnough)
    }

    @Test
    fun `a tiny area takes one tile at every zoom`() = assertEquals(9, strip(0).tiles)

    @Test
    fun `the whole world is counted without overflowing and does not fit`() {
        val world = MapArea(north = 90.0, south = -90.0, east = 180.0, west = -180.0)
        assertEquals(5_348_160, world.tiles)
        assertFalse(world.isSmallEnough)
    }

    @Test
    fun `an area without width or across the date line does not fit`() {
        assertFalse(MapArea(north = 10.1, south = 10.0, east = 77.0, west = 77.0).isSmallEnough)
        assertFalse(MapArea(north = 10.1, south = 10.0, east = -179.9, west = 179.9).isSmallEnough)
    }
}
