package app.meel.core.sensors

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StepHistoryTest {
    private val day = LocalDate.of(2026, 3, 1)

    @Test
    fun `no steps is not the same as not read`() {
        assertEquals(StepHistory(emptyMap(), isComplete = true), historyOf(listOf(emptyMap(), mapOf(day to 0L))))
        assertEquals(StepHistory(emptyMap(), isComplete = false), historyOf(listOf(emptyMap(), null)))
    }

    @Test
    fun `keeps what was read when another part failed`() {
        assertEquals(StepHistory(mapOf(day to 800L), isComplete = false), historyOf(listOf(mapOf(day to 800L), null)))
    }
}
