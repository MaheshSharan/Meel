package app.meel.core.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

class GpsExpiryTest {
    @Test
    fun `a position tells of the signal for ten seconds`() {
        val takenNanos = 50_000_000_000L
        assertEquals(10_000L, gpsExpiresIn(takenNanos, nowElapsedMillis = 50_000))
        assertEquals(1L, gpsExpiresIn(takenNanos, nowElapsedMillis = 59_999))
        assertEquals(0L, gpsExpiresIn(takenNanos, nowElapsedMillis = 60_000))
    }
}
