package app.meel.core.model

import kotlin.math.roundToInt

private const val STEP_GOAL_STEP = 500
private const val WEEKLY_GOAL_STEP = 5

/** How far goals can be set, and how much one press moves them. */
object Goals {
    val STEPS = 1_000..50_000

    /** A week's distance, in kilometres or miles. */
    val WEEKLY = 5..300

    fun weekly(me: Profile): Int = (me.weeklyGoalM / me.units.splitM).roundToInt()

    fun changeSteps(me: Profile, presses: Int): Profile = me.copy(stepGoal = (me.stepGoal + presses * STEP_GOAL_STEP).coerceIn(STEPS))

    fun changeWeekly(me: Profile, presses: Int): Profile =
        me.copy(weeklyGoalM = (weekly(me) + presses * WEEKLY_GOAL_STEP).coerceIn(WEEKLY) * me.units.splitM)
}
