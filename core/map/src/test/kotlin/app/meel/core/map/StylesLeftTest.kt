package app.meel.core.map

import org.junit.Assert.assertEquals
import org.junit.Test

class StylesLeftTest {
    @Test
    fun `resuming saves only the styles that are not there yet`() {
        assertEquals(listOf(LIGHT_STYLE, DARK_STYLE), stylesLeft(emptyList()))
        assertEquals(listOf(DARK_STYLE), stylesLeft(listOf(LIGHT_STYLE)))
    }
}
