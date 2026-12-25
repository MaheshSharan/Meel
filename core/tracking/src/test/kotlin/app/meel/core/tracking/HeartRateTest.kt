package app.meel.core.tracking

import app.meel.core.model.HeartSample
import app.meel.core.model.RunEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `reads one and two byte values`() {
        assertEquals(158, HeartRate.parse(bytes(0x00, 158)))
        assertEquals(158, HeartRate.parse(bytes(0x01, 158, 0)))
        assertEquals("contact seen", 90, HeartRate.parse(bytes(0x06, 90)))
    }

    @Test
    fun `refuses broken values and a strap that is not worn`() {
        assertNull(HeartRate.parse(bytes()))
        assertNull(HeartRate.parse(bytes(0x01, 158)))
        assertNull(HeartRate.parse(bytes(0x04, 90)))
        assertNull(HeartRate.parse(bytes(0x00, 0)))
        assertNull(HeartRate.parse(bytes(0x01, 0xFF, 0xFF)))
    }

    @Test
    fun `leaves out readings from pauses`() {
        val events = listOf(RunEvent(0, true, null), RunEvent(10, false, null), RunEvent(20, true, null), RunEvent(30, false, null))
        val kept = HeartRate.during(events, listOf(HeartSample(5, 100), HeartSample(15, 200), HeartSample(25, 141)))
        assertEquals(listOf(100, 141), kept.map { it.bpm })
        assertEquals(121, HeartRate.average(kept))
        assertNull(HeartRate.average(emptyList()))
    }
}
