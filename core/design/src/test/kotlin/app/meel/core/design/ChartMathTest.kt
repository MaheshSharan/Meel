package app.meel.core.design

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ChartMathTest {
    @Test
    fun `a touch picks the bar or point under it`() {
        assertEquals(0, barAt(-5f, 240f, 24))
        assertEquals(6, barAt(65f, 240f, 24))
        assertEquals(23, barAt(240f, 240f, 24))
        assertEquals(1, pointAt(6f, 100f, 11).coerceAtMost(1))
        assertEquals(10, pointAt(500f, 100f, 11))
        assertEquals(0, pointAt(50f, 100f, 1))
    }

    @Test
    fun `a touch next to a side axis picks what is drawn there`() {
        // 330 wide with a 30 wide axis leaves 300 for 31 bars or points.
        val width = 330f - 30f
        assertEquals(30, barAt(300f / 31 * 30.5f, width, 31))
        assertEquals(30, barAt(320f, width, 31))
        assertEquals(30, pointAt(295f, width, 31, edge = 5f))
        assertEquals(15, pointAt(150f, width, 31, edge = 5f))
        assertEquals(0, pointAt(5f, width, 31, edge = 5f))
    }

    @Test
    fun `labels and bubbles stay inside the chart`() {
        assertEquals(0f, clampStart(5f, 40f, 300f))
        assertEquals(260f, clampStart(299f, 40f, 300f))
        assertEquals(80f, clampStart(100f, 40f, 300f))
        assertEquals(0f, clampStart(10f, 400f, 300f))
    }

    @Test
    fun `the top of the chart is a round number`() {
        assertEquals(1.0, niceTop(0.0), 0.0)
        assertEquals(1_000.0, niceTop(873.0), 1e-9)
        assertEquals(8_000.0, niceTop(8_000.0), 1e-9)
        assertEquals(0.4, niceTop(0.3), 1e-9)
        assertEquals(1.0, niceTop(Double.NaN), 0.0)
        assertEquals(1.0, niceTop(Double.POSITIVE_INFINITY), 0.0)
    }

    @Test
    fun `side numbers are short, also below zero`() {
        inLanguage(Locale.US) {
            val values = listOf(0.0, 2.5, 500.0, 1_000.0, 1_500.0, -2.5, -0.01, -1_500.0, Double.NaN)
            assertEquals(listOf("0", "2.5", "500", "1k", "1.5k", "-2.5", "0", "-1.5k", ""), values.map(::axisNumber))
        }
    }

    @Test
    fun `side numbers use the decimal sign of the language`() {
        inLanguage(Locale.GERMANY) { assertEquals("2,5", axisNumber(2.5)) }
    }

    private fun inLanguage(locale: Locale, check: () -> Unit) {
        val before = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            check()
        } finally {
            Locale.setDefault(before)
        }
    }
}
