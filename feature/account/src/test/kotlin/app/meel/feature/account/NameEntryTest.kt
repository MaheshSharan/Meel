package app.meel.feature.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameEntryTest {
    @Test
    fun `says what is wrong with a name`() {
        assertEquals(R.string.account_name_missing, nameProblem("  "))
        assertNull(nameProblem("a".repeat(40)))
        assertEquals(R.string.account_name_too_long, nameProblem("a".repeat(41)))
    }
}
