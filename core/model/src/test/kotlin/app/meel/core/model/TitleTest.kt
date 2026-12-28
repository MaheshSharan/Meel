package app.meel.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleTest {
    @Test
    fun `cutting a title never splits an emoji`() {
        assertEquals("abc", "abc\uD83C\uDFC3".takeWhole(4))
        assertEquals("abc\uD83C\uDFC3", "abc\uD83C\uDFC3".takeWhole(5))
        assertEquals("ab", "abc".takeWhole(2))
    }
}
