package app.meel.core.model

import kotlinx.serialization.Serializable

/** The maximum heart rates that can be set. */
val MAX_HEART_RANGE = 100..230

/** Five bands of effort, each a tenth of the maximum heart rate. Below half of it no zone counts. */
enum class HeartZone(val fromPercent: Int, val label: String) {
    ONE(50, "Very light"), TWO(60, "Light"), THREE(70, "Moderate"), FOUR(80, "Hard"), FIVE(90, "Maximum");

    val number get() = ordinal + 1

    companion object {
        /** Null below the first zone or without a maximum. */
        fun of(bpm: Int, maxHeartRate: Int?): HeartZone? =
            if (maxHeartRate == null) null else entries.lastOrNull { bpm * 100 >= it.fromPercent * maxHeartRate }
    }
}

/** Time spent in each [HeartZone] of an activity, in their order. */
@Serializable
data class HeartZones(val millis: List<Long>) {
    operator fun get(zone: HeartZone) = millis.getOrElse(zone.ordinal) { 0L }

    val total get() = millis.sum()
}
