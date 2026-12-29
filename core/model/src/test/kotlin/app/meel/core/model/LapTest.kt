package app.meel.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LapTest {
    @Test
    fun `a lap counts the time since the one before`() {
        val first = Lap.after(null, 60_000, 200.0)
        assertEquals(Lap(1, 60_000, 60_000, 200.0), first)
        assertEquals(Lap(2, 150_000, 90_000, 500.0), Lap.after(first, 150_000, 500.0))
    }

    @Test
    fun `a clock taken back by an automatic pause makes no negative lap`() {
        val pressed = Lap(1, 64_000, 64_000, 200.0)
        val paused = Lap.after(pressed, 61_000, 200.0)
        assertEquals(Lap(2, 64_000, 0, 200.0), paused)
        assertEquals(30_000, Lap.after(paused, 94_000, 300.0).lapMillis)
    }
}
