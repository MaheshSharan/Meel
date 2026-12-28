package app.meel.core.model

/** What to take away from an activity with a route. The numbers are places among its track points. */
sealed interface Cut {
    /** Only the way from [from] to [to] stays. */
    data class Trim(val from: Int, val to: Int) : Cut
}
