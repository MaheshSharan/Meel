package app.meel.feature.activities

import androidx.compose.material3.ExperimentalMaterial3Api
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
class PickableDaysTest {
    private val today = LocalDate.of(2026, 3, 1)
    private val days = UpTo(today)

    private fun millis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun `days still to come cannot be picked`() {
        assertTrue(days.isSelectableDate(millis(today)))
        assertFalse(days.isSelectableDate(millis(today.plusDays(1))))
        assertFalse(days.isSelectableYear(2027))
    }
}
