package app.meel.core.tracking

import app.meel.core.model.HeartSample
import app.meel.core.model.RunEvent
import kotlin.math.roundToInt

object HeartRate {
    private val POSSIBLE = 25..250

    /** Reads the Bluetooth Heart Rate Measurement value. Null when it is broken or the strap has no skin contact. */
    fun parse(value: ByteArray): Int? {
        if (value.size < 2) return null
        val flags = value[0].toInt()
        val isWide = flags and 1 != 0
        val knowsContact = flags and 4 != 0
        if (knowsContact && flags and 2 == 0) return null
        if (isWide && value.size < 3) return null
        val low = value[1].toInt() and 0xFF
        val bpm = if (isWide) low or ((value[2].toInt() and 0xFF) shl 8) else low
        return bpm.takeIf { it in POSSIBLE }
    }

    /** The readings taken while the run was going. */
    fun during(events: List<RunEvent>, samples: List<HeartSample>): List<HeartSample> {
        val stretches = events.zipWithNext().filter { (from, to) -> from.isRunning && !to.isRunning }
        return samples.filter { sample -> stretches.any { (from, to) -> sample.atMillis in from.atMillis..to.atMillis } }
    }

    fun average(samples: List<HeartSample>): Int? = samples.takeIf { it.isNotEmpty() }?.map { it.bpm }?.average()?.roundToInt()
}
