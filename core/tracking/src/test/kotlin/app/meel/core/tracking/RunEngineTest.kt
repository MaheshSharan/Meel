package app.meel.core.tracking

import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.Fix
import app.meel.core.model.RunEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class RunEngineTest {
    private val noise = Random(1)

    /** Heads north at 3 m/s with 2 m of GPS noise, except while standing from second 600 to 660. */
    private fun fixes(seconds: Int) = buildList {
        var meters = 0.0
        for (s in 1..seconds) {
            val isStanding = s in 600..660
            if (!isStanding) meters += 3.0
            add(
                Fix(
                    atMillis = s * 1_000L, elapsedNanos = s * 1_000_000_000L,
                    latitude = 12.9 + (meters + noise.nextGaussian() * 2) / Geo.METERS_PER_DEGREE,
                    longitude = 77.6 + noise.nextGaussian() * 2 / 108_000,
                    accuracyM = 4f, altitudeM = null, altitudeAccuracyM = null, mslAltitudeM = null,
                    speedMps = if (isStanding) 0f else 3f, speedAccuracyMps = 0.4f, bearingDeg = 0f, stepCounter = null,
                ),
            )
        }
    }

    @Test
    fun `noisy run with a stop keeps its distance and leaves out the stop`() {
        val events = listOf(RunEvent(0, true, 100), RunEvent(1_260_000, false, 3_100))
        val run = Analysis.finish(ActivityType.RUN, true, events, fixes(1_260))
        assertEquals(3_600.0, run.snapshot.distanceM, 36.0)
        assertEquals(1_199_000.0, run.snapshot.movingMillis.toDouble(), 6_000.0)
        assertEquals(3_000L, run.steps)
        assertEquals(333_000.0, Analysis.splits(run.snapshot.points, 1_000.0)[1].movingMillis.toDouble(), 6_000.0)
        assertEquals(333_000.0, Analysis.fastest(run.snapshot.points, 1_000)!!.toDouble(), 8_000.0)
        assertNull(Analysis.fastest(run.snapshot.points, 5_000))
    }

    @Test
    fun `sitting still with drifting gps is no route`() {
        val drift = List(600) { s ->
            Fix(
                s * 1_000L, s * 1_000_000_000L, 12.9 + noise.nextGaussian() * 12 / Geo.METERS_PER_DEGREE, 77.6 + noise.nextGaussian() * 12 / 108_000,
                14f, null, null, null, 0.9f, 0.8f, 40f, stepCounter = 500,
            )
        }
        val events = listOf(RunEvent(0, true, 500), RunEvent(600_000, false, 500))
        val run = Analysis.finish(ActivityType.WALK, false, events, drift)
        assertEquals(0.0, run.snapshot.distanceM, 0.0)
        assertTrue(run.snapshot.points.isEmpty())
        assertEquals(600_000, run.snapshot.movingMillis)
        assertTrue(RunEngine.replay(ActivityType.WALK, false, events, drift).snapshot(600_000).distanceM < 1)
    }

    /** A walk at 1.2 m/s with the step counter not moving, as with the phone in a pushed stroller. */
    @Test
    fun `pushing a stroller keeps its distance`() {
        val walk = List(500) { s ->
            Fix(
                s * 1_000L, s * 1_000_000_000L, 12.9 + (s * 1.2 + noise.nextGaussian() * 2) / Geo.METERS_PER_DEGREE, 77.6,
                4f, null, null, null, 1.2f, 0.4f, 0f, stepCounter = 500,
            )
        }
        val events = listOf(RunEvent(0, true, 500), RunEvent(500_000, false, 500))
        // The first seconds pass before the movement has held long enough to be believed.
        for (run in listOf(RunEngine.replay(ActivityType.WALK, true, events, walk).snapshot(500_000), Analysis.finish(ActivityType.WALK, true, events, walk).snapshot)) {
            assertEquals(585.0, run.distanceM, 25.0)
            assertEquals(490_000.0, run.movingMillis.toDouble(), 10_000.0)
        }
    }

    @Test
    fun `walking with steps in bursts keeps its distance`() {
        val walk = fixes(500).map { it.copy(stepCounter = it.atMillis / 5_000 * 8) }
        val run = Analysis.finish(ActivityType.WALK, false, listOf(RunEvent(0, true, 0), RunEvent(500_000, false, 800)), walk)
        assertEquals(1_500.0, run.snapshot.distanceM, 25.0)
    }

    @Test
    fun `heights keep one level when only some fixes know the sea level`() {
        // Flat ground 900 m above the sea, where the ellipsoid lies 90 m higher than the sea.
        val flat = fixes(300).mapIndexed { i, fix -> fix.copy(altitudeM = 810.0, mslAltitudeM = 900.0.takeIf { i >= 100 && i % 3 != 0 }) }
        val events = listOf(RunEvent(0, true, null), RunEvent(300_000, false, null))
        val live = RunEngine.replay(ActivityType.RUN, false, events, flat).snapshot(300_000)
        for (run in listOf(live, Analysis.finish(ActivityType.RUN, false, events, flat).snapshot)) {
            assertEquals(0.0, run.climbM, 0.0)
            assertTrue(run.points.all { it.altitudeM == 900f })
        }
    }

    /** Runs at 3 m/s for 100 s, loses the signal for 200 s and stands still when it returns, [aheadM] further on. While it records, and again when it is saved. */
    private fun afterGap(aheadM: Double): List<RunSnapshot> {
        val before = fixes(100)
        val after = List(30) { i ->
            val atMillis = (300 + i) * 1_000L
            before.last().copy(
                atMillis = atMillis, elapsedNanos = atMillis * 1_000_000, latitude = before.last().latitude + aheadM / Geo.METERS_PER_DEGREE,
                speedMps = 0f,
            )
        }
        val events = listOf(RunEvent(0, true, null), RunEvent(330_000, false, null))
        return listOf(
            RunEngine.replay(ActivityType.RUN, true, events, before + after).snapshot(330_000),
            Analysis.finish(ActivityType.RUN, true, events, before + after).snapshot,
        )
    }

    @Test
    fun `a stop right after lost signal keeps what was run unseen`() {
        for (run in afterGap(aheadM = 600.0)) {
            assertEquals(900.0, run.distanceM, 20.0)
            assertEquals(300_000.0, run.movingMillis.toDouble(), 2_000.0)
        }
    }

    @Test
    fun `lost signal while standing adds no time`() {
        for (run in afterGap(aheadM = 20.0)) assertEquals(100_000.0, run.movingMillis.toDouble(), 2_000.0)
    }

    @Test
    fun `after lost signal the filter carries no speed over`() {
        val filter = TrackFilter()
        val before = fixes(100)
        before.forEach(filter::accept)
        val last = before.last()
        // Stands still 20 m further on, with the signal back after 200 s.
        val latitude = last.latitude + 20 / Geo.METERS_PER_DEGREE
        val after = List(30) { i ->
            val atMillis = (300 + i) * 1_000L
            filter.accept(last.copy(atMillis = atMillis, elapsedNanos = atMillis * 1_000_000, latitude = latitude, speedMps = 0f))!!
        }
        for (fix in after) {
            assertEquals(0.0, fix.speedMps!!.toDouble(), 0.1)
            assertEquals(0.0, Geo.distance(latitude, last.longitude, fix.latitude, fix.longitude), 3.0)
        }
    }

    @Test
    fun `splits climb what the whole run climbed`() {
        // Uphill 8 m a kilometre, less than one split would count on its own, with 4 m of wobble on top.
        val hill = fixes(1_000).mapIndexed { i, fix -> fix.copy(altitudeM = 900.0 + i * 0.024 + if (i % 2 == 0) 0.0 else 4.0) }
        val events = listOf(RunEvent(0, true, null), RunEvent(1_000_000, false, null))
        val run = Analysis.finish(ActivityType.RUN, false, events, hill).snapshot

        assertTrue(run.climbM > 15)
        assertEquals(run.climbM, Analysis.splits(run.points, 1_000.0).sumOf { it.climbM }, 0.01)
        // Wobble smaller than the threshold of GPS heights is no climb, on terrain heights it would be.
        val flat = run.points.mapIndexed { i, point -> point.copy(altitudeM = 900f + if (i % 2 == 0) 0 else 4) }
        assertEquals(0.0, Analysis.splits(flat, 1_000.0, ClimbSource.FILE).sumOf { it.climbM }, 0.0)
        assertTrue(Analysis.splits(flat, 1_000.0, ClimbSource.TERRAIN).sumOf { it.climbM } > 100)
    }

    @Test
    fun `manual pause and missing gps still give the right time`() {
        val events = listOf(RunEvent(0, true, null), RunEvent(60_000, false, null), RunEvent(100_000, true, null))
        val engine = RunEngine.replay(ActivityType.RUN, true, events, emptyList())
        assertEquals(80_000, engine.snapshot(120_000).movingMillis)
    }

    @Test
    fun `dead time after a kill is cut out, a quick restart is not`() {
        val events = listOf(RunEvent(0, true, 100))
        assertTrue(interruption(events, emptyList(), 600_000, 700, nowMillis = 605_000, stepCounter = 900).isEmpty())
        val gap = interruption(events, emptyList(), 600_000, 700, nowMillis = 10_000_000, stepCounter = 900)
        val run = Analysis.finish(ActivityType.RUN, true, events + gap + RunEvent(10_000_000, false, 950), emptyList())
        assertEquals(600_001, run.snapshot.movingMillis)
        assertEquals(650L, run.steps)
        assertTrue(interruption(events + gap.first(), emptyList(), 600_000, 700, 20_000_000, null).isEmpty())
    }
}
