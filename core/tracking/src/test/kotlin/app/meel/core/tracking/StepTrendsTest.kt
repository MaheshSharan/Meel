package app.meel.core.tracking

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StepTrendsTest {
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `averages only days with steps inside the range`() {
        val days = mapOf(monday to 4_000L, monday.plusDays(1) to 0L, monday.plusDays(2) to 8_000L, monday.plusDays(9) to 90_000L)
        assertEquals(6_000, StepTrends.average(days, monday, monday.plusDays(6)))
        assertEquals(0, StepTrends.average(days, monday.minusDays(9), monday.minusDays(1)))
    }

    @Test
    fun `the usual day adds up hour by hour`() {
        val early = List(24) { if (it == 7) 1_000L else 0L }
        val late = List(24) { if (it == 18) 3_000L else 0L }
        val usual = StepTrends.usualDay(listOf(early, late, List(24) { 0L }))
        assertEquals(listOf(0L, 500L, 500L, 2_000L, 2_000L), listOf(6, 7, 17, 18, 23).map { usual[it] })
        assertEquals(emptyList<Long>(), StepTrends.usualDay(emptyList()))
    }
}
