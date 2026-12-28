package app.meel.core.map

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.UnknownHostException

class GoogleFailureTest {
    @Test
    fun `replaces the words of the network`() {
        val cause = UnknownHostException("Unable to resolve host \"tile.googleapis.com\"")
        assertEquals(GOOGLE_UNREACHED, googleFailure(cause).message)
    }

    @Test
    fun `keeps what Google said`() {
        assertEquals("Google: API key not valid.", googleFailure(GoogleRefusal("Google: API key not valid.")).message)
    }
}
