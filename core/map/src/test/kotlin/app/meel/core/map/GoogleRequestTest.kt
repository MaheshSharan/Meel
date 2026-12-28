package app.meel.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleRequestTest {
    @Test
    fun `asks for the zoom of the tiles on screen`() {
        assertEquals(16, tileZoom(15.0))
        assertEquals(22, tileZoom(24.0))
    }

    @Test
    fun `takes only characters a key can hold`() {
        assertTrue(isPlausibleGoogleKey("A".repeat(39)))
        assertFalse(isPlausibleGoogleKey("A".repeat(30) + "&zoom=1"))
        assertFalse(isPlausibleGoogleKey("short"))
    }
}
