package app.meel.core.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class RunClockTest {
    private val start = RunClock.resume(null, wallMillis = 1_000_000, elapsedMillis = 5_000)

    @Test
    fun `a run keeps its time when the phone clock is set back`() {
        assertEquals(1_000_000, start.at(5_000))
        // After a kill in the same boot the phone clock reads an hour earlier.
        val again = RunClock.resume(start.offsetMillis, wallMillis = -2_600_000, elapsedMillis = 65_000)
        assertEquals(1_060_000, again.at(65_000))
    }

    @Test
    fun `after a restart the time never runs back`() {
        assertEquals(2_000_000, RunClock.resume(null, 2_000_000, elapsedMillis = 30_000, lastKnownMillis = 1_500_000).at(30_000))
        assertEquals(1_500_001, RunClock.resume(null, 900_000, elapsedMillis = 30_000, lastKnownMillis = 1_500_000).at(30_000))
    }
}
