package app.meel.core.model

import kotlinx.serialization.Serializable

/** One reading of the hardware step counter, which counts from zero since the last boot. */
@Serializable
data class StepSample(val atMillis: Long, val bootCount: Int, val counter: Long)

/** Steps in one clock hour, from Google's on-device log. */
@Serializable
data class StepHour(val startMillis: Long, val steps: Long)
