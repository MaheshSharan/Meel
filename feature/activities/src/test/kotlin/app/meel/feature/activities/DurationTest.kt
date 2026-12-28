package app.meel.feature.activities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationTest {
    @Test
    fun `parts of a time are whole numbers`() {
        assertEquals(5_400_000L, durationMillis("1", "30", ""))
        assertEquals(5_400_000L, durationMillis("", "90", "0"))
        assertNull(durationMillis("1.5", "", ""))
        assertNull(durationMillis("1", "-5", ""))
        assertNull(durationMillis("0", "", "0"))
    }
}
