package app.meel.feature.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameEntryTest {
    @Test
    fun `says what is wrong with a name`() {
        assertEquals("Enter your name", nameProblem("  "))
        assertNull(nameProblem("a".repeat(40)))
        assertEquals("Use 40 characters or fewer", nameProblem("a".repeat(41)))
    }
}
