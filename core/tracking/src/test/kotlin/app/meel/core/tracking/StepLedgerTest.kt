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
}
