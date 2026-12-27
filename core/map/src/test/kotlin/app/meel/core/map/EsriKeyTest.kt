package app.meel.core.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EsriKeyTest {
    @Test
    fun `accepts a key shaped like ArcGIS keys`() {
        assertTrue(isPlausibleEsriKey("AAPTxy8BH1VEsoebNVZXo8HurExample_key-1234.abc"))
    }

    @Test
    fun `refuses text that would change the address`() {
        assertFalse(isPlausibleEsriKey("abcdefghijklmnopqrstuvwxyz&f=html"))
        assertFalse(isPlausibleEsriKey("abcdefghij klmnopqrstuvwxyz"))
        assertFalse(isPlausibleEsriKey("short"))
    }
}
