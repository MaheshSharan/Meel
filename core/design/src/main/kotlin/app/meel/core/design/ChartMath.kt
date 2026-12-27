package app.meel.core.design

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Which of [count] equal slots across [width] holds [x]. */
internal fun barAt(x: Float, width: Float, count: Int): Int = (x / width * count).toInt().coerceIn(0, count - 1)

/** The nearest of [count] points spread across [width], starting and ending [edge] inside it. */
internal fun pointAt(x: Float, width: Float, count: Int, edge: Float = 0f): Int =
    if (count < 2) 0 else ((x - edge) / (width - 2 * edge) * (count - 1)).roundToInt().coerceIn(0, count - 1)

/** Left edge of something [size] wide centred on [center] that stays between 0 and [width]. */
internal fun clampStart(center: Float, size: Float, width: Float): Float = (center - size / 2).coerceIn(0f, (width - size).coerceAtLeast(0f))

/** A round number at or above [max] whose half is round too. */
fun niceTop(max: Double): Double {
    if (max <= 0) return 1.0
    val scale = 10.0.pow(floor(log10(max)))
    return scale * listOf(1.0, 1.2, 1.6, 2.0, 2.4, 4.0, 5.0, 6.0, 8.0, 10.0).first { it * scale >= max * 0.999 }
}

/** Short numbers for the side of a chart: 0, 2.5, 500, 1k, 1.5k. */
fun axisNumber(value: Double): String {
    val (number, suffix) = if (value >= 1_000) value / 1_000 to "k" else value to ""
    val tenths = (number * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}$suffix" else "${tenths / 10}.${tenths % 10}$suffix"
}
