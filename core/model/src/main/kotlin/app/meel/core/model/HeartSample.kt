package app.meel.core.model

/** One reading from a Bluetooth heart rate sensor. */
data class HeartSample(val atMillis: Long, val bpm: Int)
