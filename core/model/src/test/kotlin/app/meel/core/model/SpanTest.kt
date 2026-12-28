package app.meel.core.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class SpanTest {
    private val today = LocalDate.of(2026, 3, 31)

    private val phoneLocale = Locale.getDefault()

    @Before
    fun setLocale() = Locale.setDefault(Locale.UK)

    @After
    fun restoreLocale() = Locale.setDefault(phoneLocale)

    @Test
    fun `a week starts on the day the locale starts it`() {
        val week = Span.WEEK.slots(today, 0)
        assertEquals(LocalDate.of(2026, 3, 30), week.first().from)
        assertEquals(LocalDate.of(2026, 4, 5), week.last().until)
        assertEquals(LocalDate.of(2026, 3, 29), today.weekStart(Locale.US))
        assertEquals(DayOfWeek.SUNDAY, weekDays(Locale.US).first())
    }

    @Test
    fun `going back from a long month reaches a short one`() {
        val month = Span.MONTH.slots(today, 1)
        assertEquals(28, month.size)
        assertEquals(LocalDate.of(2026, 2, 28), month.last().until)
    }

    @Test
    fun `a year has whole months without gaps`() {
        val year = Span.YEAR.slots(today, 2)
        assertEquals(LocalDate.of(2024, 1, 1), year.first().from)
        assertEquals(LocalDate.of(2024, 12, 31), year.last().until)
        year.zipWithNext { a, b -> assertEquals(a.until.plusDays(1), b.from) }
    }

    @Test
    fun `an open period stays put when the date rolls over`() {
        Span.entries.forEach { span ->
            val opened = span.opened(today, 1)
            assertEquals(1, span.back(today, opened))
            assertEquals(2, span.back(span.slots(today, -1).first().from, opened))
        }
        assertEquals(null, Span.WEEK.opened(today, 0))
    }

    @Test
    fun `a running period is compared with the same part of the one before`() {
        val wednesday = LocalDate.of(2026, 3, 18)
        assertEquals(LocalDate.of(2026, 3, 11), Span.WEEK.comparedWith(wednesday, 0).endInclusive)
        assertEquals(LocalDate.of(2026, 2, 18), Span.MONTH.comparedWith(wednesday, 0).endInclusive)
        assertEquals(LocalDate.of(2025, 3, 18), Span.YEAR.comparedWith(wednesday, 0).endInclusive)
        assertEquals(LocalDate.of(2026, 1, 31), Span.MONTH.comparedWith(wednesday, 1).endInclusive)
        assertEquals(LocalDate.of(2026, 2, 28), Span.MONTH.comparedWith(today, 0).endInclusive)
    }
}
