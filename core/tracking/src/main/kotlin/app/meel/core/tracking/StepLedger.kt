package app.meel.core.tracking

import app.meel.core.model.StepSample

object StepLedger {
    /**
     * Steps the counter proves were walked in [from, until): only what lies between readings inside it.
     * [samples] must be in time order. A reboot restarts the counter, so a later boot adds its new count alone.
     *
     * Within a boot only a new highest count adds steps. A lower one is a glitch in the sensor, or a changed phone
     * clock that put the readings out of order, and counting up from it again would invent steps.
     */
    fun stepsWithin(samples: List<StepSample>, from: Long, until: Long): Long {
        val highest = mutableMapOf<Int, Long>()
        var steps = 0L
        for (sample in samples) {
            if (sample.atMillis < from || sample.atMillis >= until) continue
            val before = highest[sample.bootCount]
            steps += when {
                before != null -> (sample.counter - before).coerceAtLeast(0)
                highest.isNotEmpty() && highest.keys.all { it < sample.bootCount } -> sample.counter
                else -> 0
            }
            highest[sample.bootCount] = maxOf(before ?: 0, sample.counter)
        }
        return steps
    }
}
