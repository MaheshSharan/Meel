package app.meel.core.tracking

import app.meel.core.model.Intervals
import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalClockTest {
    @Test
    fun `goes through warm-up, work and rest and leaves out the last rest`() {
        val clock = IntervalClock(Intervals(repeats = 2, workMillis = 60_000, restMillis = 30_000, warmUpMillis = 100_000))
        assertEquals(IntervalStage(IntervalPhase.WARM_UP, 0, leftMillis = 1_000), clock.advance(99_000, 200.0))
        assertEquals(IntervalStage(IntervalPhase.WORK, 1, leftMillis = 59_000), clock.advance(101_000, 210.0))
        assertEquals(IntervalStage(IntervalPhase.REST, 1, leftMillis = 25_000), clock.advance(165_000, 400.0))
        assertEquals(IntervalStage(IntervalPhase.WORK, 2, leftMillis = 60_000), clock.advance(190_000, 450.0))
        assertEquals(IntervalStage(IntervalPhase.DONE, 2), clock.advance(250_000, 700.0))
    }

    @Test
    fun `work by distance rests from the moment it was reached`() {
        val clock = IntervalClock(Intervals(repeats = 3, workM = 400.0, restMillis = 60_000))
        assertEquals(100.0, clock.advance(70_000, 300.0).leftM!!, 0.01)
        assertEquals(IntervalStage(IntervalPhase.REST, 1, leftMillis = 60_000), clock.advance(95_000, 402.0))
        assertEquals(IntervalStage(IntervalPhase.WORK, 2, leftM = 400.0), clock.advance(155_000, 500.0))
    }

    @Test
    fun `one late update can pass several stretches`() {
        val clock = IntervalClock(Intervals(repeats = 3, workMillis = 10_000, restMillis = 10_000))
        assertEquals(IntervalStage(IntervalPhase.WORK, 3, leftMillis = 5_000), clock.advance(45_000, 0.0))
    }
}
