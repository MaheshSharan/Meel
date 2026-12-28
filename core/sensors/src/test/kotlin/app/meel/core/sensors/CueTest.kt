package app.meel.core.sensors

import app.meel.core.model.ActivityType
import app.meel.core.model.Plan
import app.meel.core.model.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class CueTest {
    private val running = LiveRun(ActivityType.RUN, Plan(), Units.METRIC, snapshotAt = 0)
    private val lost = running.copy(isGpsLost = true)

    @Test
    fun `losing the signal and getting it back are each told once`() {
        val watch = GpsWatch()
        assertNull(watch.cue(running))
        assertEquals("GPS signal lost", watch.cue(lost))
        assertNull(watch.cue(lost))
        assertEquals("GPS signal is back", watch.cue(running))
        assertNull(watch.cue(running))
    }

    @Test
    fun `nothing is told during a pause, only what still differs after it`() {
        val watch = GpsWatch()
        assertNull(watch.cue(lost.copy(isPaused = true)))
        assertEquals("GPS signal lost", watch.cue(lost))
        assertNull(watch.cue(running.copy(isPaused = true)))
        assertEquals("GPS signal is back", watch.cue(running))
    }

    @Test
    fun `cues are read in English`() {
        assertEquals(Locale.UK, cueLocale(Locale.UK))
        assertEquals(Locale.US, cueLocale(Locale.GERMANY))
    }
}
