package app.meel.core.model

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val FEET_PER_M = 3.28084
private const val SLOWEST_PACE_MILLIS = 60 * 60_000L

/** The seven days of a week, from the day it starts on where the phone is set to. */
fun weekDays(locale: Locale = Locale.getDefault()): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return List(7) { first.plus(it.toLong()) }
}

/** The first day of this week. */
fun LocalDate.weekStart(locale: Locale = Locale.getDefault()): LocalDate = with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))

/** Every number the app shows is formatted here. */
object Format {
    const val EMPTY = "–"

    fun distance(meters: Double, units: Units, decimals: Int = 2): String =
        String.format(Locale.getDefault(), "%.${decimals}f", floor(meters / units.splitM, decimals))

    fun distanceUnit(units: Units) = if (units == Units.METRIC) "km" else "mi"

    fun paceUnit(units: Units) = "/${distanceUnit(units)}"

    /** Time per kilometre or mile, or a dash when standing still. */
    fun pace(movingMillis: Long, meters: Double, units: Units, leastMeters: Double = 10.0): String {
        if (meters < leastMeters) return EMPTY
        val millis = (movingMillis / (meters / units.splitM)).roundToLong()
        return if (millis > SLOWEST_PACE_MILLIS) EMPTY else duration(millis)
    }

    fun duration(millis: Long): String {
        val seconds = millis / 1_000
        val tail = String.format(Locale.US, "%02d", seconds % 60)
        val hours = seconds / 3_600
        val minutes = seconds / 60 % 60
        return if (hours > 0) "$hours:${String.format(Locale.US, "%02d", minutes)}:$tail" else "$minutes:$tail"
    }

    /** A span of time in words: "3 h 20 min", "45 min". */
    fun hoursMinutes(millis: Long): String {
        val minutes = millis / 60_000
        return when {
            minutes < 60 -> "$minutes min"
            minutes % 60 == 0L -> "${minutes / 60} h"
            else -> "${minutes / 60} h ${minutes % 60} min"
        }
    }

    /** A full hour of the day, "6 AM" or "06:00" as the phone is set. */
    fun hour(hour: Int, is24: Boolean): String = LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h a"))

    /** The hour that starts at [hour]: "6 – 7 AM", "11 AM – 12 PM" or "06:00 – 07:00". */
    fun hourRange(hour: Int, is24: Boolean): String {
        val next = (hour + 1) % 24
        val from = if (!is24 && hour / 12 == next / 12) LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern("h")) else hour(hour, is24)
        return "$from – ${hour(next, is24)}"
    }

    fun date(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))

    /** A lap against the one before, in the whole seconds shown on screen. */
    fun lapChange(lapMillis: Long, beforeMillis: Long): String {
        val change = lapMillis / 1_000 - beforeMillis / 1_000
        return when {
            change < 0 -> "${duration(-change * 1_000)} faster"
            change > 0 -> "${duration(change * 1_000)} slower"
            else -> "Same time"
        }
    }

    /** Hundredths of a second, for the stopwatch. */
    fun hundredths(millis: Long): String = String.format(Locale.US, "%02d", millis / 10 % 100)

    fun climb(meters: Double?, units: Units): String = when {
        meters == null -> EMPTY
        units == Units.METRIC -> "${meters.roundToInt()}"
        else -> "${(meters * FEET_PER_M).roundToInt()}"
    }

    fun climbUnit(units: Units) = if (units == Units.METRIC) "m" else "ft"

    fun count(number: Long): String = NumberFormat.getIntegerInstance().format(number)

    fun megabytes(bytes: Long): String = String.format(Locale.getDefault(), "%.1f MB", bytes / 1_048_576.0)

    fun day(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (ChronoUnit.DAYS.between(date, today)) {
        0L -> "Today"
        1L -> "Yesterday"
        in 2L..6L -> date.format(DateTimeFormatter.ofPattern("EEEE"))
        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yyyy"))
    }

    fun effort(level: Int) = when (level) {
        in 1..2 -> "Easy"
        in 3..4 -> "Moderate"
        in 5..6 -> "Hard"
        in 7..8 -> "Very hard"
        else -> "All out"
    }

    fun raceName(meters: Int) = when (meters) {
        1_609 -> "1 mile"
        21_097 -> "Half marathon"
        42_195 -> "Marathon"
        else -> if (meters < 1_000) "$meters m" else "${meters / 1_000} km"
    }

    /** Words for the voice coach. */
    fun spokenDuration(millis: Long): String {
        val seconds = (millis / 1_000).toInt()
        val parts = listOf(seconds / 3_600 to "hour", seconds / 60 % 60 to "minute", seconds % 60 to "second")
        return parts.filter { it.first > 0 }.joinToString(" ") { (n, unit) -> "$n $unit${if (n == 1) "" else "s"}" }
    }

    /** Rounded to what is worth hearing: tens of metres, or tenths of a kilometre or mile. */
    fun spokenDistance(meters: Double, units: Units): String {
        val tens = (meters / 10).roundToInt().coerceAtLeast(1) * 10
        return when {
            units == Units.IMPERIAL && meters >= units.splitM / 4 -> spokenTenths(meters / units.splitM, "mile")
            tens < 1_000 -> "$tens metres"
            else -> spokenTenths(meters / 1_000, "kilometre")
        }
    }

    /** Always with a dot, as the words around it are English. */
    private fun spokenTenths(value: Double, unit: String): String {
        val number = String.format(Locale.US, "%.1f", value).removeSuffix(".0")
        return "$number $unit${if (number == "1") "" else "s"}"
    }

    /** Estimate from body weight and distance, the usual rule of thumb for running and walking. */
    fun calories(type: ActivityType, weightKg: Float, meters: Double): Long =
        (weightKg * meters / 1_000 * if (type == ActivityType.RUN) 1.036 else 0.73).roundToLong()

    /** Walking distance for a number of steps, with an average step of 0.7 m. */
    fun stepMeters(steps: Long) = steps * 0.7

    /** Rounds down, so 4.999 km never shows as 5.00. */
    private fun floor(value: Double, decimals: Int): Double {
        val scale = Math.pow(10.0, decimals.toDouble())
        return kotlin.math.floor(value * scale + 1e-6) / scale
    }
}
