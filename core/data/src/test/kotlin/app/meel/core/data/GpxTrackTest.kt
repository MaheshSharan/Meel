package app.meel.core.data

import app.meel.core.model.ClimbSource
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxTrackTest {
    /** A position every [everySeconds] at 3 m/s heading north, starting [fromM] metres along. */
    private fun run(startSecond: Long, seconds: Int, fromM: Double, everySeconds: Int = 1, part: Int = 1) =
        (0..seconds step everySeconds).map { s ->
            Gpx.Stamp((startSecond + s) * 1_000, 12.9 + (fromM + s * 3.0) / Geo.METERS_PER_DEGREE, 77.6, null, part)
        }

    @Test
    fun `a bus ride between two recorded stretches adds no distance or time`() {
        val track = Gpx.track(run(0, 600, fromM = 0.0) + run(1_800, 600, fromM = 12_000.0))
        assertEquals(3_600.0, track.last().distanceM, 5.0)
        assertEquals(1_200_000, track.last().movingMillis)
    }

    @Test
    fun `a new segment starts without joining the one before`() {
        val track = Gpx.track(run(0, 100, fromM = 0.0, part = 1) + run(130, 100, fromM = 2_000.0, part = 2))
        assertEquals(600.0, track.last().distanceM, 2.0)
    }

    @Test
    fun `a file with a point every two minutes keeps its distance`() {
        val track = Gpx.track(run(0, 3_600, fromM = 0.0, everySeconds = 120))
        assertEquals(10_800.0, track.last().distanceM, 15.0)
        assertEquals(3_600_000, track.last().movingMillis)
    }

    @Test
    fun `heights from a file are kept unless there are too few to draw`() {
        val points = Gpx.track(run(0, 9, fromM = 0.0))
        fun source(measured: Int) =
            Gpx.climbSourceOfFile(points.mapIndexed { i, point -> point.copy(altitudeM = if (i < measured) 900f else null) })

        assertEquals(ClimbSource.FILE, source(points.size))
        assertEquals(ClimbSource.FILE, source(points.size / 2))
        assertFalse(source(points.size).takesTerrain)
        assertTrue(source(1).takesTerrain)
        assertTrue(source(0).takesTerrain)
    }

    @Test
    fun `points out of order are left out`() {
        val stamps = run(0, 10, fromM = 0.0)
        assertEquals(11, Gpx.track(stamps + stamps).size)
    }
}
