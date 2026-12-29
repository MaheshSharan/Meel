package app.meel.core.tracking

import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.RunEvent
import org.junit.Assert.assertEquals
import org.junit.Test

/** The position leaps to somewhere nobody could have run to, and the recording carries on from there. */
class PositionJumpTest {
    /** North at 3 m/s, one fix a second. From [jumpAt] on, everything is [jumpM] further along and [climbM] higher. */
    private fun fixes(seconds: Int, jumpAt: Int, jumpM: Double, climbM: Double = 0.0, until: Int = seconds) = (1..seconds).map { s ->
        val isAway = s in jumpAt..until
        Fix(
            atMillis = s * 1_000L, elapsedNanos = s * 1_000_000_000L,
            latitude = 12.9 + (3.0 * s + if (isAway) jumpM else 0.0) / Geo.METERS_PER_DEGREE, longitude = 77.6,
            accuracyM = 5f, altitudeM = 900.0 + if (isAway) climbM else 0.0, altitudeAccuracyM = null, mslAltitudeM = null,
            speedMps = 3f, speedAccuracyMps = 0.5f, bearingDeg = 0f, stepCounter = null,
        )
    }

    private val events = listOf(RunEvent(0, true, null), RunEvent(120_000, false, null))

    /** While it records, and again when it is saved. */
    private fun both(fixes: List<Fix>) = listOf(
        RunEngine.replay(ActivityType.RUN, false, events, fixes).snapshot(120_000),
        Analysis.finish(ActivityType.RUN, false, events, fixes).snapshot,
    )

    @Test
    fun `a jump adds no distance or climb, and what follows still counts`() {
        for (run in both(fixes(120, jumpAt = 60, jumpM = 1_000_000.0, climbM = 500.0))) {
            // 119 steps of 3 m, less the few seconds until the new place is believed.
            assertEquals(348.0, run.distanceM, 12.0)
            assertEquals(0.0, run.climbM, 0.0)
        }
    }

    @Test
    fun `a jump from a bad first position adds nothing`() {
        for (run in both(fixes(120, jumpAt = 1, jumpM = 14_000_000.0, until = 5))) assertEquals(342.0, run.distanceM, 15.0)
    }

    @Test
    fun `a jump there and back adds nothing`() {
        for (run in both(fixes(120, jumpAt = 40, jumpM = 5_000.0, until = 70))) assertEquals(339.0, run.distanceM, 18.0)
    }

    @Test
    fun `ground covered while the signal was lost still counts`() {
        val gap = fixes(120, jumpAt = 1, jumpM = 0.0).filterNot { it.atMillis in 31_000L..90_000L }
        for (run in both(gap)) assertEquals(357.0, run.distanceM, 6.0)
    }
}
