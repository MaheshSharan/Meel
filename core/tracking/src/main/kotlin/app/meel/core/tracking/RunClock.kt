package app.meel.core.tracking

/**
 * The time of one run. It reads like the phone clock at the start but advances with the time since boot, so a
 * correction of the phone clock in the middle of a run neither drops positions nor stretches or shrinks the time.
 */
class RunClock private constructor(val offsetMillis: Long) {
    fun at(elapsedMillis: Long) = elapsedMillis + offsetMillis

    companion object {
        /**
         * [savedOffsetMillis] is the offset this run already had, known only until the phone restarts. Without it the
         * phone clock is taken, but never so early that time runs back behind [lastKnownMillis] of the run.
         */
        fun resume(savedOffsetMillis: Long?, wallMillis: Long, elapsedMillis: Long, lastKnownMillis: Long = 0) =
            RunClock(savedOffsetMillis ?: (maxOf(wallMillis, lastKnownMillis + 1) - elapsedMillis))
    }
}
