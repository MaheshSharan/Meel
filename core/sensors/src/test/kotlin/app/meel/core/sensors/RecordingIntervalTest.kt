package app.meel.core.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingIntervalTest {
    @Test
    fun `positions become rare only in a long pause`() {
        assertEquals(1_000L, recordingInterval(null))
        assertEquals(1_000L, recordingInterval(0))
        assertEquals(1_000L, recordingInterval(5 * 60_000L - 1))
        assertEquals(30_000L, recordingInterval(5 * 60_000L))
    }
}
