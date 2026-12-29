package app.meel.core.tracking

import app.meel.core.model.StepSample
import org.junit.Assert.assertEquals
import org.junit.Test

class StepLedgerTest {
    @Test
    fun `adds differences, survives a reboot and ignores other days`() {
        val samples = listOf(
            StepSample(5, 7, 1_000),
            StepSample(10, 7, 5_000),
            StepSample(20, 7, 5_600),
            StepSample(50, 8, 300),
            StepSample(120, 8, 900),
        )
        assertEquals(900, StepLedger.stepsWithin(samples, 10, 100))
    }

    private fun steps(vararg readings: Pair<Int, Long>) = StepLedger.stepsWithin(
        readings.mapIndexed { i, (boot, counter) -> StepSample(i.toLong(), boot, counter) }, 0, Long.MAX_VALUE,
    )

    @Test
    fun `a count that drops and comes back adds nothing twice`() {
        assertEquals(200, steps(7 to 40_000, 7 to 40_100, 7 to 0, 7 to 40_200))
    }

    @Test
    fun `readings put out of order by a changed clock add each step once`() {
        assertEquals(1_010, steps(7 to 1_000, 7 to 2_000, 7 to 1_010, 7 to 2_010))
        // The same across a reboot: the older boot's readings appear again after the newer one.
        assertEquals(350, steps(7 to 9_000, 8 to 300, 7 to 9_000, 8 to 350))
    }
}
