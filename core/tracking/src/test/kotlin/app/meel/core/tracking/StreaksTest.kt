package app.meel.core.tracking

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class StreaksTest {
    private val today = LocalDate.of(2026, 3, 10)

    private fun activity(day: LocalDate, meters: Double) = Activity(
        day.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), ActivityType.RUN, "Run",
        endedAtMillis = 0, zoneId = "UTC", distanceM = meters, movingMillis = 1_000,
    )

    @Test
    fun `a day counts for the step goal or for distance covered`() {
        val steps = mapOf(today to 8_000L, today.minusDays(1) to 7_999L)
        val activities = listOf(activity(today.minusDays(2), 500.0), activity(today.minusDays(3), 0.0))
        assertEquals(setOf(today, today.minusDays(2)), Streaks.activeDays(steps, 8_000, activities))
    }

    @Test
    fun `the current streak counts back from yesterday while today is open`() {
        assertEquals(2, Streaks.current(setOf(today.minusDays(1), today.minusDays(2), today.minusDays(4)), today))
        assertEquals(0, Streaks.current(emptySet(), today))
    }

    @Test
    fun `the longest streak can lie anywhere in the past`() {
        val days = listOf(20L, 19, 18, 17, 9, 8, 1).map { today.minusDays(it) }.toSet()
        assertEquals(4, Streaks.longest(days))
        assertEquals(0, Streaks.longest(emptySet()))
    }
}
