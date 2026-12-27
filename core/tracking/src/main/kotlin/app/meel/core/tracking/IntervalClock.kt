package app.meel.core.tracking

import app.meel.core.model.Intervals

enum class IntervalPhase { WARM_UP, WORK, REST, DONE }

/** Where an interval session stands. One of [leftMillis] and [leftM] is set until it is done. */
data class IntervalStage(val phase: IntervalPhase, val repeat: Int, val leftMillis: Long? = null, val leftM: Double? = null)

/** Walks through the stretches of [intervals]. Time and distance may only grow, so a replay after a crash gives the same answer. */
class IntervalClock(private val intervals: Intervals) {
    private class Leg(val phase: IntervalPhase, val repeat: Int, val millis: Long?, val meters: Double?)

    private val legs = buildList {
        if (intervals.warmUpMillis > 0) add(Leg(IntervalPhase.WARM_UP, 0, intervals.warmUpMillis, null))
        for (repeat in 1..intervals.repeats) {
            add(Leg(IntervalPhase.WORK, repeat, intervals.workMillis, intervals.workM))
            // Nothing follows the last one, so there is nothing to rest for.
            if (repeat < intervals.repeats && intervals.restMillis > 0) add(Leg(IntervalPhase.REST, repeat, intervals.restMillis, null))
        }
    }
    private var index = 0
    private var fromMillis = 0L
    private var fromM = 0.0

    fun advance(movingMillis: Long, distanceM: Double): IntervalStage {
        while (index < legs.size) {
            val leg = legs[index]
            val millis = leg.millis
            val meters = leg.meters
            if (millis != null && movingMillis - fromMillis < millis) break
            if (meters != null && distanceM - fromM < meters) break
            // The measured side starts exactly at the end of the leg, so late updates do not add up.
            fromMillis = if (millis != null) fromMillis + millis else movingMillis
            fromM = if (meters != null) fromM + meters else distanceM
            index++
        }
        val leg = legs.getOrNull(index) ?: return IntervalStage(IntervalPhase.DONE, intervals.repeats)
        return IntervalStage(
            leg.phase, leg.repeat, leg.millis?.let { it - (movingMillis - fromMillis) }, leg.meters?.let { it - (distanceM - fromM) },
        )
    }
}
