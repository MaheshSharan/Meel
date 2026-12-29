package app.meel.feature.activities

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchingTest {
    private fun activity(id: Long, type: ActivityType, title: String, note: String) =
        Activity(id, type, title, note, endedAtMillis = id, zoneId = "UTC", distanceM = 0.0, movingMillis = 0)

    private val all = listOf(activity(1, ActivityType.RUN, "Park loop", ""), activity(2, ActivityType.WALK, "Evening", "Around the park with Sam"))

    @Test
    fun `words are found in the title or the note whatever their case`() {
        assertEquals(listOf(1L, 2L), all.matching(null, " PARK ").map { it.id })
        assertEquals(listOf(2L), all.matching(ActivityType.WALK, "park").map { it.id })
        assertEquals(emptyList<Long>(), all.matching(null, "hill").map { it.id })
        assertEquals(2, all.matching(null, "").size)
    }
}
