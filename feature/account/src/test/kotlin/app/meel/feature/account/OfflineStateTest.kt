package app.meel.feature.account

import app.meel.core.map.OfflineArea
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineStateTest {
    @Test
    fun `does not list the area being downloaded`() {
        val saved = OfflineArea(1, "Home", 10, isComplete = true)
        val running = OfflineArea(2, "Work", 5, isComplete = false)
        assertEquals(listOf(saved), OfflineState(listOf(running, saved), active = 2).listed)
        assertEquals(listOf(running, saved), OfflineState(listOf(running, saved)).listed)
    }
}
