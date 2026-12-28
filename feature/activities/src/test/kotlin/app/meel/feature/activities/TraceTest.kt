package app.meel.feature.activities

import app.meel.core.model.HeartSample
import app.meel.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class TraceTest {
    private fun point(distanceM: Double, movingMillis: Long) = TrackPoint(0, 0.0, 0.0, null, distanceM, movingMillis, 0f)

    @Test
    fun `values are read at even steps of distance`() {
        val points = listOf(point(0.0, 0), point(10.0, 4_000), point(100.0, 40_000))
        assertEquals(listOf(0.0, 20_000.0, 40_000.0), alongDistance(points, 2) { it.movingMillis.toDouble() })
    }

    @Test
    fun `a pause shows in the times of the heart rate`() {
        val heart = listOf(0L, 1_000, 2_000, 600_000, 601_000).map { HeartSample(5_000 + it, 120) }
        assertEquals(listOf(0L, 1_000, 2_000, 600_000, 601_000), Trace(emptyList(), heart, emptyList()).beatTimes)
    }
}
