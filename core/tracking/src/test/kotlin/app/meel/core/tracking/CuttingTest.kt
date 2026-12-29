package app.meel.core.tracking

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.Cut
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val START = 1_000_000L

class CuttingTest {
    /** A point each second, 3 m apart, climbing 1 m each. */
    private val points = (0..100).map { TrackPoint(START + it * 1_000L, 12.0 + it * 3.0 / 111_000, 77.0, 900f + it, it * 3.0, it * 1_000L, 3f) }

    private val activity = Activity(
        START, ActivityType.RUN, "Run", endedAtMillis = START + 102_000, zoneId = "UTC", distanceM = 300.0, movingMillis = 102_000,
        climbM = 100.0, climbSource = ClimbSource.GPS, steps = 250, hasRoute = true, averageHeart = 130, maxHeart = 180,
    )
    private val laps = listOf(Lap(1, 10_000, 10_000, 30.0), Lap(2, 50_000, 40_000, 150.0), Lap(3, 90_000, 40_000, 270.0))
    private val heart = listOf(HeartSample(START + 5_000, 180), HeartSample(START + 40_000, 120), HeartSample(START + 60_000, 140))

    private fun cut(cut: Cut) = Cutting.apply(cut, activity, points, laps, heart)

    @Test
    fun `trimming keeps what lies between and starts it from nothing`() {
        val piece = cut(Cut.Trim(20, 80)).single()
        val kept = piece.activity
        assertEquals(START + 20_000, kept.id)
        assertEquals(START + 80_000, kept.endedAtMillis)
        assertEquals(180.0, kept.distanceM, 1e-6)
        assertEquals(60_000, kept.movingMillis)
        assertEquals(60.0, kept.climbM!!, 1e-6)
        assertNull(kept.steps)
        assertEquals(130, kept.averageHeart)
        assertEquals(140, kept.maxHeart)
        assertEquals(listOf(Lap(1, 30_000, 30_000, 90.0)), piece.laps)
        assertEquals(0.0, piece.points.first().distanceM, 1e-6)
        assertEquals(0, piece.points.first().movingMillis)
    }

    @Test
    fun `an untouched end keeps what was measured past the last point`() {
        val kept = cut(Cut.Trim(20, 100)).single().activity
        assertEquals(82_000, kept.movingMillis)
        assertEquals(activity.endedAtMillis, kept.endedAtMillis)
    }

    @Test
    fun `what is cut out counts for nothing`() {
        val piece = cut(Cut.Crop(30, 70)).single()
        val kept = piece.activity
        assertEquals(START, kept.id)
        assertEquals(activity.endedAtMillis, kept.endedAtMillis)
        assertEquals(180.0, kept.distanceM, 1e-6)
        assertEquals(62_000, kept.movingMillis)
        // 30 m up on each side, not the 40 m in between.
        assertEquals(60.0, kept.climbM!!, 1e-6)
        assertEquals(60.0, Analysis.splits(piece.points, 100.0, kept.climbSource).sumOf { it.climbM }, 1e-6)
        assertEquals(listOf(Lap(1, 10_000, 10_000, 30.0), Lap(2, 50_000, 40_000, 150.0)), piece.laps)
        assertEquals(listOf(HeartSample(START + 5_000, 180)), piece.heart)
        assertEquals(piece.points[30].distanceM, piece.points[31].distanceM, 0.0)
    }

    @Test
    fun `two parts share out everything once`() {
        val (first, second) = cut(Cut.Split(40))
        assertEquals(START, first.activity.id)
        assertEquals(START + 40_000, second.activity.id)
        assertEquals(activity.distanceM, first.activity.distanceM + second.activity.distanceM, 1e-6)
        assertEquals(activity.movingMillis, first.activity.movingMillis + second.activity.movingMillis)
        assertEquals(100.0, first.activity.climbM!! + second.activity.climbM!!, 1e-6)
        assertEquals(heart, first.heart + second.heart)
        assertEquals(listOf(Lap(1, 10_000, 10_000, 30.0)), first.laps)
        assertEquals(listOf(Lap(1, 10_000, 10_000, 30.0), Lap(2, 50_000, 40_000, 150.0)), second.laps)
        assertTrue(cut(Cut.Split(2)).isEmpty())
    }

    @Test
    fun `nothing to take away or too little left is refused`() {
        assertTrue(cut(Cut.Trim(0, 100)).isEmpty())
        assertTrue(cut(Cut.Trim(50, 55)).isEmpty())
        assertTrue(cut(Cut.Trim(80, 20)).isEmpty())
    }
}
