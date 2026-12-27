package app.meel.core.tracking

import java.time.LocalDate

/** Averages and comparisons over day totals. */
object StepTrends {
    /** Average over the days from [from] to [until] that have any number. Days without the app say nothing. */
    fun average(days: Map<LocalDate, Long>, from: LocalDate, until: LocalDate): Long {
        val counted = days.filter { (day, steps) -> day in from..until && steps > 0 }.values
        return if (counted.isEmpty()) 0 else counted.sum() / counted.size
    }

    /** The usual running total at the end of each hour, from the hours of earlier days. Empty when there are none. */
    fun usualDay(days: Collection<List<Long>>): List<Long> {
        val counted = days.filter { it.sum() > 0 }
        if (counted.isEmpty()) return emptyList()
        return List(24) { hour -> counted.sumOf { day -> day.take(hour + 1).sum() } / counted.size }
    }
}
