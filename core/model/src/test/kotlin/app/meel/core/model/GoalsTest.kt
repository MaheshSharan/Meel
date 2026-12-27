package app.meel.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GoalsTest {
    private val me = Profile(createdAtMillis = 0, name = "A", stepGoal = 8_000, weeklyGoalM = 20_000.0)

    @Test
    fun `goals move by a step and stop at their ends`() {
        assertEquals(8_500, Goals.changeSteps(me, 1).stepGoal)
        assertEquals(1_000, Goals.changeSteps(me, -100).stepGoal)
        assertEquals(25_000.0, Goals.changeWeekly(me, 1).weeklyGoalM, 0.0)
        assertEquals(5_000.0, Goals.changeWeekly(me, -10).weeklyGoalM, 0.0)
    }
}
