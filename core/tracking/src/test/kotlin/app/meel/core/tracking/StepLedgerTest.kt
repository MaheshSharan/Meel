package app.meel.core.tracking

import app.meel.core.model.StepSample
import org.junit.Assert.assertEquals
import org.junit.Test

class StepLedgerTest {
    private val hour = 3_600_000L

    private fun sample(atHour: Int, boot: Int, counter: Long, bootedAtHour: Int = 0) =
        StepSample(atHour * hour, (atHour - bootedAtHour) * hour, boot, counter, "Asia/Kolkata")

    @Test
    fun `first reading adds nothing, later readings add the difference`() {
        val samples = listOf(sample(1, 7, 5_000), sample(2, 7, 5_600), sample(3, 7, 6_000))
        assertEquals(1_000, StepLedger.stepsBetween(samples, 0, 24 * hour))
    }

    @Test
    fun `reboot keeps steps from both sides`() {
        val samples = listOf(sample(1, 7, 5_000), sample(2, 7, 5_600), sample(5, 8, 300, bootedAtHour = 4))
        assertEquals(900, StepLedger.stepsBetween(samples, 0, 24 * hour))
        assertEquals(300, StepLedger.stepsBetween(samples, 4 * hour, 5 * hour))
    }

    @Test
    fun `steps across midnight are split between the days`() {
        val samples = listOf(sample(23, 7, 1_000), sample(25, 7, 1_200))
        assertEquals(100, StepLedger.stepsBetween(samples, 0, 24 * hour))
        assertEquals(100, StepLedger.stepsBetween(samples, 24 * hour, 48 * hour))
    }

    @Test
    fun `two readings at the same instant do not divide by zero`() {
        val samples = listOf(sample(1, 7, 10), sample(1, 7, 14))
        assertEquals(4, StepLedger.stepsBetween(samples, 0, 24 * hour))
    }
}
