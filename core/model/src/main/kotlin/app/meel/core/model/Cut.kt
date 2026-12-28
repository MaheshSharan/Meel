package app.meel.core.model

/** What to take away from an activity with a route. The numbers are places among its track points. */
sealed interface Cut {
    /** Only the way from [from] to [to] stays. */
    data class Trim(val from: Int, val to: Int) : Cut

    /** The way between [from] and [to] goes, and what lies before and after it is joined. */
    data class Crop(val from: Int, val to: Int) : Cut
}
