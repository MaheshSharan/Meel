package app.meel.core.map

import app.meel.core.model.TrackPoint
import app.meel.core.model.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceMarksTest {
    /** A point every [stepM] up to [km]. */
    private fun way(km: Int, stepM: Int = 500) = (0..km * 1_000 / stepM).map {
        TrackPoint(it * 1_000L, 12.0, 77.0, null, (it * stepM).toDouble(), it * 1_000L, 3f)
    }

    @Test
    fun `a short way is marked at every kilometre`() =
        assertEquals(listOf("1 km", "2 km", "3 km"), distanceMarks(way(3), Units.METRIC).map { it.text })

    @Test
    fun `however long the way, there are only a few marks`() {
        for (km in listOf(50, 600, 1_000, 21_000, 100_000)) {
            val marks = distanceMarks(way(km, stepM = 1_000), Units.METRIC)
            assertTrue("$km km has ${marks.size}", marks.size in 1..12)
        }
    }
}
