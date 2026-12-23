package app.meel.core.tracking

import app.meel.core.model.StepSample
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Turns raw counter readings into step totals. Totals are always derived, never stored. */
object StepLedger {

    /** Steps walked in [from, until), given [samples] ordered by time. */
    fun stepsBetween(samples: List<StepSample>, from: Long, until: Long): Long =
        samples.zipWithNext { a, b -> segment(a, b).stepsWithin(from, until) }.sum().roundToLong()

    private fun segment(a: StepSample, b: StepSample): Segment {
        val sameCount = a.bootCount == b.bootCount && b.counter >= a.counter
        return if (sameCount) {
            Segment(a.atMillis, b.atMillis, b.counter - a.counter)
        } else {
            // The counter restarted at zero, so everything on it happened after that boot.
            Segment(max(a.atMillis, b.bootedAtMillis), b.atMillis, b.counter)
        }
    }

    private class Segment(val start: Long, val end: Long, val steps: Long) {
        // shortcut: steps are spread evenly between two readings, add finer samples if hourly charts need it
        fun stepsWithin(from: Long, until: Long): Double {
            if (end <= start) return if (end in from until until) steps.toDouble() else 0.0
            val overlap = min(end, until) - max(start, from)
            return if (overlap <= 0) 0.0 else steps * overlap.toDouble() / (end - start)
        }
    }
}
