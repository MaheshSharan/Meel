package app.meel.core.data

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.distanceByShoe
import org.junit.Assert.assertEquals
import org.junit.Test

class ShoeTest {
    private fun activity(id: Long, meters: Double, shoeId: Long?) = Activity(
        id = id, type = ActivityType.RUN, title = "Run", endedAtMillis = id + 1, zoneId = "UTC", distanceM = meters, movingMillis = 1, shoeId = shoeId,
    )

    @Test
    fun `adds up the distance of each pair`() {
        val activities = listOf(activity(1, 1_000.0, 7), activity(2, 500.0, 7), activity(3, 200.0, 8), activity(4, 900.0, null))
        assertEquals(mapOf(7L to 1_500.0, 8L to 200.0), activities.distanceByShoe())
    }
}
