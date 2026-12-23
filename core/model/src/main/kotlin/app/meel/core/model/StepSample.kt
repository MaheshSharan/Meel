package app.meel.core.model

/** One reading of the hardware step counter, which counts from zero since the last boot. */
data class StepSample(
    val atMillis: Long,
    val sinceBootMillis: Long,
    val bootCount: Int,
    val counter: Long,
    val zoneId: String,
) {
    val bootedAtMillis get() = atMillis - sinceBootMillis
}
