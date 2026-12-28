package app.meel.core.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartSpeechTest {
    @Test
    fun `says the bars that hold something`() {
        val days = listOf("Mon", "Tue", "Wed")
        val values = listOf(2.0, 0.0, 3.0)
        assertEquals("Mon: 2, Wed: 3", spokenBars(values) { Tip(values[it].toInt().toString(), days[it]) })
        assertEquals("Nothing yet", spokenBars(listOf(0.0)) { Tip("0", "") })
    }

    @Test
    fun `says the range of a line and where it ends`() {
        val line = Line("Height", listOf(5f, 9f, 7f), Color.Black)
        assertEquals("Height: between 5 m and 9 m, ending at 7 m", spokenLine(line, Scale(0f, 10f) { "${it.toInt()} m" }))
    }
}
