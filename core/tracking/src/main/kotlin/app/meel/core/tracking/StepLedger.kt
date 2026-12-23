package app.meel.core.tracking

import app.meel.core.model.StepSample

object StepLedger {
    /**
     * Steps the counter proves were walked in [from, until): only stretches that start and end inside it.
     * [samples] must be in time order. A reboot restarts the counter, so that stretch adds the new count alone.
     */
    fun stepsWithin(samples: List<StepSample>, from: Long, until: Long): Long =
        samples.filter { it.atMillis in from until until }.zipWithNext { a, b ->
            if (a.bootCount == b.bootCount && b.counter >= a.counter) b.counter - a.counter else b.counter
        }.sum()
}
