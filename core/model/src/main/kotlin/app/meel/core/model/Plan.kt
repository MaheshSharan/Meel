package app.meel.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Hard and easy stretches in turn. Work is measured in metres or in time, whichever is set. */
@Serializable
data class Intervals(
    val repeats: Int,
    val workM: Double? = null,
    val workMillis: Long? = null,
    val restMillis: Long,
    val warmUpMillis: Long = 0,
) {
    init {
        require(repeats in 1..MAX_REPEATS) { "Bad number of repeats" }
        require((workM == null) != (workMillis == null)) { "Work needs a distance or a time" }
        require((workM ?: 1.0) > 0 && (workMillis ?: 1) > 0 && restMillis >= 0 && warmUpMillis >= 0) { "Bad length" }
    }

    companion object {
        const val MAX_REPEATS = 30
    }
}

/** What the person set before the start. Everything is optional, and empty means just record. */
@Serializable
data class Plan(
    val targetM: Double? = null,
    val targetMillis: Long? = null,
    val intervals: Intervals? = null,
    /** A [SavedRoute] to follow. */
    val routeId: Long? = null,
) {
    fun toJson(): String = Json.encodeToString(this)

    companion object {
        /** Throws an IllegalArgumentException when [text] is not a plan. */
        fun fromJson(text: String): Plan = Json.decodeFromString(text)
    }
}
