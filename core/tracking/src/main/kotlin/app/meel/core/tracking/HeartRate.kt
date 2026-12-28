package app.meel.core.tracking

import app.meel.core.model.HeartSample
import app.meel.core.model.HeartZone
import app.meel.core.model.HeartZones
import app.meel.core.model.RunEvent
import kotlin.math.roundToInt

object HeartRate {
    private val POSSIBLE = 25..250

    /** A reading counts until the next one, but no longer than this after a sensor went quiet. */
    private const val MOST_HELD_MILLIS = 5_000L

    /** Time in each zone while the run was going. Null without a maximum or without readings. */
    fun zones(events: List<RunEvent>, samples: List<HeartSample>, maxHeartRate: Int?): HeartZones? {
        if (maxHeartRate == null) return null
        val millis = LongArray(HeartZone.entries.size)
        var readings = 0
        events.zipWithNext().filter { (from, to) -> from.isRunning && !to.isRunning }.forEach { (from, to) ->
            val stretch = samples.filter { it.atMillis in from.atMillis..to.atMillis }
            readings += stretch.size
            stretch.forEachIndexed { i, sample ->
                val until = minOf(stretch.getOrNull(i + 1)?.atMillis ?: to.atMillis, sample.atMillis + MOST_HELD_MILLIS)
                HeartZone.of(sample.bpm, maxHeartRate)?.let { millis[it.ordinal] += until - sample.atMillis }
            }
        }
        return HeartZones(millis.toList()).takeIf { readings > 0 }
    }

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
