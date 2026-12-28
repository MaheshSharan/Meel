package app.meel.core.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One bar of a chart: the days it covers and its label. */
data class Slot(val from: LocalDate, val until: LocalDate, val label: String)

/** A stretch of the calendar and how charts divide it. */
enum class Span {
    WEEK, MONTH, YEAR;

    /** The bars of the period that lies [back] periods before the one with [today]. */
    fun slots(today: LocalDate, back: Int): List<Slot> {
        val locale = Locale.getDefault()
        return when (this) {
            WEEK -> List(7) {
                val day = today.weekStart().minusWeeks(back.toLong()).plusDays(it.toLong())
                Slot(day, day, day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale))
            }
            MONTH -> {
                val first = today.withDayOfMonth(1).minusMonths(back.toLong())
                List(first.lengthOfMonth()) {
                    val day = first.plusDays(it.toLong())
                    Slot(day, day, if (it % 7 == 0) "${it + 1}" else "")
                }
            }
            YEAR -> List(12) {
                val month = LocalDate.of(today.year - back, it + 1, 1)
                Slot(month, month.plusMonths(1).minusDays(1), month.month.getDisplayName(TextStyle.NARROW, locale))
            }
        }
    }

    /**
     * How many periods before the one with [today] the open one lies. [opened] is its first epoch day,
     * or null for the current period, which moves on with the date.
     */
    fun back(today: LocalDate, opened: Long?): Int {
        if (opened == null) return 0
        val from = LocalDate.ofEpochDay(opened)
        val between = when (this) {
            WEEK -> ChronoUnit.WEEKS.between(from.weekStart(), today.weekStart())
            MONTH -> ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(today))
            YEAR -> (today.year - from.year).toLong()
        }
        return between.toInt().coerceAtLeast(0)
    }

    /** What to keep as the open period, [back] periods before the one with [today]. */
    fun opened(today: LocalDate, back: Int): Long? = if (back <= 0) null else slots(today, back).first().from.toEpochDay()

    fun title(today: LocalDate, back: Int): String {
        val slots = slots(today, back)
        return when (this) {
            WEEK -> if (back == 0) "This week" else {
                val day = DateTimeFormatter.ofPattern("d MMM")
                "${slots.first().from.format(day)} to ${slots.last().until.format(day)}"
            }
            MONTH -> slots.first().from.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
            YEAR -> "${slots.first().from.year}"
        }
    }
}
