package app.meel.core.sensors

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class HealthConnectCallTest {
    private fun answer(failure: Exception) = runBlocking { askHealthConnect({ "failed" }) { throw failure } }

    @Test
    fun `a failing call gets the fallback instead of crashing`() {
        listOf(SecurityException(), IOException(), IllegalStateException()).forEach { assertEquals("failed", answer(it)) }
    }

    @Test
    fun `a cancelled call stays cancelled`() {
        assertThrows(CancellationException::class.java) { answer(CancellationException()) }
    }
}
