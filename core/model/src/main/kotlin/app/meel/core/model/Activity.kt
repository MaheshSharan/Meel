package app.meel.core.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ActivityType { RUN, WALK }

/**
 * Where the heights and the climb come from. Terrain data is the best the app can measure, since the phone has no
 * barometer. Heights that came in an imported [FILE] belong to the person, so terrain data never replaces them.
 */
enum class ClimbSource {
    NONE, GPS, TERRAIN, FILE;

    val takesTerrain get() = this == NONE || this == GPS
}

/** A finished run or walk. The start time doubles as the id, so importing the same file twice changes nothing. */
@Serializable
data class Activity(
    val id: Long,
    val type: ActivityType,
    val title: String,
    val note: String = "",
    /** How hard it felt, 1 to 10. */
    val effort: Int? = null,
    val endedAtMillis: Long,
    val zoneId: String,
    val distanceM: Double,
    val movingMillis: Long,
    val climbM: Double? = null,
    val climbSource: ClimbSource = ClimbSource.NONE,
    val steps: Long? = null,
    val hasRoute: Boolean = false,
    /** Beats per minute, when a heart rate sensor was worn. */
    val averageHeart: Int? = null,
    val maxHeart: Int? = null,
    /** The person typed the distance or time, so computing the recording again must leave them. */
    val hasEnteredMeasures: Boolean = false,
) {
    val startedAtMillis get() = id
    val date: LocalDate get() = Instant.ofEpochMilli(id).atZone(ZoneId.of(zoneId)).toLocalDate()

    /** Effort times minutes, the session-RPE method. */
    val load get() = effort?.let { it * (movingMillis / 60_000).toInt() }
}

data class TrackPoint(
    val atMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Float?,
    val distanceM: Double,
    val movingMillis: Long,
    val speedMps: Float,
)

data class Split(val index: Int, val distanceM: Double, val movingMillis: Long, val climbM: Double)

data class BestEffort(val activityId: Long, val distanceM: Int, val movingMillis: Long)

/** One press of the lap button. [totalMillis] is the clock at that moment, [lapMillis] the time since the lap before. */
@Serializable
data class Lap(val number: Int, val totalMillis: Long, val lapMillis: Long, val distanceM: Double)

/** Start, pause, resume and finish of a run. [stepCounter] is steps since boot at that moment. */
data class RunEvent(val atMillis: Long, val isRunning: Boolean, val stepCounter: Long?)
