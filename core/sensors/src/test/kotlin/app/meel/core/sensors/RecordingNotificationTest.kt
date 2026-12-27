package app.meel.core.sensors

import app.meel.core.model.ActivityType
import app.meel.core.model.Plan
import app.meel.core.model.Units
import app.meel.core.sensors.NotificationAction.FINISH
import app.meel.core.sensors.NotificationAction.LAP
import app.meel.core.sensors.NotificationAction.PAUSE
import app.meel.core.sensors.NotificationAction.RESUME
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingNotificationTest {
    // The uptime is given, because a test has no Android clock.
    private val running = LiveRun(ActivityType.RUN, Plan(), Units.METRIC, snapshotAt = 0)

    @Test
    fun `a running activity cannot be finished from the notification`() {
        assertEquals(listOf(PAUSE, LAP), actionsFor(running))
    }

    @Test
    fun `a paused activity can be resumed or finished`() {
        assertEquals(listOf(RESUME, FINISH), actionsFor(running.copy(isPaused = true)))
    }

    @Test
    fun `nothing can be pressed while saving or before the run is read back`() {
        assertEquals(emptyList<NotificationAction>(), actionsFor(running.copy(isPaused = true, isSaving = true)))
        assertEquals(emptyList<NotificationAction>(), actionsFor(null))
    }
}
