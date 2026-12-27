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
}
