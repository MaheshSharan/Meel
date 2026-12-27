package app.meel.core.tracking

import app.meel.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class LongWayTest {
    private fun point(distanceM: Double, movingMillis: Long) = TrackPoint(movingMillis, 12.0, 77.0, null, distanceM, movingMillis, 3f)

    @Test
    fun `a usual way has a split for every kilometre`() {
        assertEquals(1_000.0, Analysis.splitLength(0.0, 1_000.0), 0.0)
        assertEquals(1_000.0, Analysis.splitLength(200_000.0, 1_000.0), 0.0)
        assertEquals(2_000.0, Analysis.splitLength(200_001.0, 1_000.0), 0.0)
    }

    @Test
    fun `however long the way, its splits stay few and add up to it`() {
        for (length in listOf(201_500.0, 21_426_200.0, 1e9)) {
            val points = listOf(point(0.0, 0), point(length, 1_000_000))
            val splits = Analysis.splits(points, Analysis.splitLength(length, 1_000.0))
            assertEquals(true, splits.size in 2..200)
            assertEquals(length, splits.sumOf { it.distanceM }, 1.0)
        }
    }
}
