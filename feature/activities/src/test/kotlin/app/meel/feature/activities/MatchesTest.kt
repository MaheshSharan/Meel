package app.meel.feature.activities

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchesTest {
    private fun activity(id: Long, title: String = "Run") =
        Activity(id, ActivityType.RUN, title, endedAtMillis = id, zoneId = "UTC", distanceM = 0.0, movingMillis = 0)

    @Test
    fun `a match that was deleted or renamed shows as it is now`() {
        val found = listOf(activity(2), activity(1))
        assertEquals(listOf(activity(1, "Loop")), found.asStillThere(listOf(activity(3), activity(1, "Loop"))))
    }
}
