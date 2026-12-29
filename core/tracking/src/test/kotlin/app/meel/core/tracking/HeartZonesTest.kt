package app.meel.core.tracking

import app.meel.core.model.HeartSample
import app.meel.core.model.HeartZone
import app.meel.core.model.HeartZones
import app.meel.core.model.RunEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartZonesTest {
    @Test
    fun `zones are tenths of the maximum from half of it`() {
        assertNull(HeartZone.of(99, 200))
        assertEquals(HeartZone.ONE, HeartZone.of(100, 200))
        assertEquals(HeartZone.FOUR, HeartZone.of(179, 200))
        assertEquals(HeartZone.FIVE, HeartZone.of(210, 200))
        assertNull(HeartZone.of(150, null))
    }

    @Test
    fun `counts each reading until the next, without pauses or long silences`() {
        val events = listOf(RunEvent(0, true, null), RunEvent(20_000, false, null), RunEvent(60_000, true, null), RunEvent(62_000, false, null))
        val samples = listOf(HeartSample(0, 110), HeartSample(1_000, 150), HeartSample(30_000, 190), HeartSample(61_000, 190))
        // The reading at 1 s holds five seconds, the one during the pause counts nowhere.
        assertEquals(HeartZones(listOf(1_000, 0, 5_000, 0, 1_000)), HeartRate.zones(events, samples, 200))
        assertNull(HeartRate.zones(events, emptyList(), 200))
        assertNull(HeartRate.zones(events, samples, null))
    }
}
