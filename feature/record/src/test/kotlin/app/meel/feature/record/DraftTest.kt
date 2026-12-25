package app.meel.feature.record

import app.meel.core.model.Plan
import app.meel.core.model.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftTest {
    @Test
    fun `an open goal plans nothing`() = assertEquals(Plan(), Draft().toPlan(Units.METRIC))

    @Test
    fun `a distance follows the units`() {
        assertEquals(5_000.0, Draft(goal = Goal.DISTANCE).toPlan(Units.METRIC).targetM!!, 0.001)
        assertEquals(8_046.72, Draft(goal = Goal.DISTANCE).toPlan(Units.IMPERIAL).targetM!!, 0.001)
    }

    @Test
    fun `only the chosen goal counts`() {
        val plan = Draft(goal = Goal.TIME, minutes = 45).toPlan(Units.METRIC)
        assertEquals(2_700_000L, plan.targetMillis)
        assertNull(plan.targetM)
        assertNull(plan.intervals)
    }

    @Test
    fun `intervals keep their work, rest and warm-up`() {
        val intervals = Draft(goal = Goal.INTERVALS, work = Work.MIN2, repeats = 4, restSeconds = 60, warmUpMinutes = 0).toPlan(Units.METRIC).intervals!!
        assertEquals(4, intervals.repeats)
        assertEquals(120_000L, intervals.workMillis)
        assertNull(intervals.workM)
        assertEquals(60_000L, intervals.restMillis)
        assertEquals(0L, intervals.warmUpMillis)
    }
}
