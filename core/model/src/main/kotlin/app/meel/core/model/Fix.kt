package app.meel.core.model

/** One raw position from the phone, stored untouched so old runs can be recomputed by a better engine. */
data class Fix(
    val atMillis: Long,
    val elapsedNanos: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val altitudeM: Double?,
    val altitudeAccuracyM: Float?,
    val mslAltitudeM: Double?,
    val speedMps: Float?,
    val speedAccuracyMps: Float?,
    val bearingDeg: Float?,
    /** Raw step sensor value at this moment, steps since boot. */
    val stepCounter: Long?,
)
