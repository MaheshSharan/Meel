package app.meel.core.tracking

import app.meel.core.model.Activity
import java.time.LocalDate

/** Days in a row on which the person moved. */
object Streaks {
    val MILESTONES = listOf(3, 7, 14, 30, 100, 365)

    /** A day counts when the step goal is reached or a run or walk covered some distance. */
    fun activeDays(stepDays: Map<LocalDate, Long>, stepGoal: Int, activities: List<Activity>): Set<LocalDate> =
        stepDays.filterValues { it >= stepGoal }.keys + activities.filter { it.distanceM > 0 }.map { it.date }

    /** Days in a row up to today. A day still in progress does not break the streak. */
    fun current(days: Set<LocalDate>, today: LocalDate): Int {
        val end = if (today in days) today else today.minusDays(1)
        return generateSequence(end) { it.minusDays(1) }.takeWhile { it in days }.count()
    }

    fun longest(days: Set<LocalDate>): Int {
        var best = 0
        var run = 0
        var before: LocalDate? = null
        days.sorted().forEach { day ->
            run = if (before?.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            before = day
        }
        return best
    }
}
