package app.meel.core.map

import app.meel.core.model.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TerrainZoomTest {
    private fun eastwards(degrees: Double) = List(2_001) { Position(20.0, 70.0 + degrees * it / 2_000) }

    @Test
    fun `takes the finest heights for a short route and coarser ones for a long route`() {
        assertEquals(12, terrainZoom(eastwards(0.1)))
        assertEquals(10, terrainZoom(eastwards(8.0)))
    }

    @Test
    fun `gives up before loading when even coarse heights are too many`() {
        assertNull(terrainZoom(eastwards(60.0)))
    }
}
