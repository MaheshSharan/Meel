package app.meel.core.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatTest {
    private val before = Locale.getDefault()

    @Before
    fun english() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(before)

    @Test
    fun `distance rounds down so a goal never shows early`() {
        assertEquals("4.99", Format.distance(4_999.0, Units.METRIC))
        assertEquals("5.00", Format.distance(5_000.0, Units.METRIC))
        assertEquals("1.00", Format.distance(1_609.344, Units.IMPERIAL))
    }

    @Test
    fun `lap change has no milliseconds and matches the shown lap times`() {
        assertEquals("0:27 faster", Format.lapChange(100_900, 127_100))
        assertEquals("1:05 slower", Format.lapChange(185_000, 120_000))
        assertEquals("Same time", Format.lapChange(60_900, 60_100))
        assertEquals("0:01 slower", Format.lapChange(61_000, 60_999))
    }

    @Test
    fun `pace is a dash when standing still`() {
        assertEquals("5:00", Format.pace(1_500_000, 5_000.0, Units.METRIC))
        assertEquals(Format.EMPTY, Format.pace(60_000, 5.0, Units.METRIC))
        assertEquals(Format.EMPTY, Format.pace(7_200_000, 1_000.0, Units.METRIC))
    }

    @Test
    fun `duration shows hours only when there are any`() {
        assertEquals("0:09", Format.duration(9_999))
        assertEquals("59:59", Format.duration(3_599_000))
        assertEquals("1:00:05", Format.duration(3_605_000))
    }

    @Test
    fun `spoken time leaves out zeros and uses the singular`() {
        assertEquals("1 hour 5 seconds", Format.spokenDuration(3_605_000))
        assertEquals("2 minutes 1 second", Format.spokenDuration(121_000))
    }

    @Test
    fun `spoken distances are rounded`() {
        assertEquals("400 metres", Format.spokenDistance(397.4, Units.METRIC))
        assertEquals("1 kilometre", Format.spokenDistance(996.0, Units.METRIC))
        assertEquals("1.2 kilometres", Format.spokenDistance(1_234.0, Units.METRIC))
        assertEquals("200 metres", Format.spokenDistance(200.0, Units.IMPERIAL))
        assertEquals("0.5 miles", Format.spokenDistance(800.0, Units.IMPERIAL))
        assertEquals("1 mile", Format.spokenDistance(1_600.0, Units.IMPERIAL))
    }

    @Test
    fun `hours read in the phone's style`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals(listOf("12 AM", "6 AM", "12 PM", "6 PM"), listOf(0, 6, 12, 18).map { Format.hour(it, is24 = false) })
            assertEquals("06:00", Format.hour(6, is24 = true))
            assertEquals("6 – 7 AM", Format.hourRange(6, is24 = false))
            assertEquals("11 AM – 12 PM", Format.hourRange(11, is24 = false))
            assertEquals("23:00 – 00:00", Format.hourRange(23, is24 = true))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `long spans read in hours and minutes`() {
        assertEquals("45 min", Format.hoursMinutes(45 * 60_000L))
        assertEquals("2 h", Format.hoursMinutes(120 * 60_000L))
        assertEquals("3 h 20 min", Format.hoursMinutes(200 * 60_000L + 59_000))
    }
}
