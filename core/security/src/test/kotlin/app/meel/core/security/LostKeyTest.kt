package app.meel.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.ProviderException
import javax.crypto.AEADBadTagException

class LostKeyTest {
    @Test
    fun `a new phone or one whose key opens has lost nothing`() {
        assertFalse(isKeyLost(hasDatabase = false, hasKeyFile = false) {})
        assertFalse(isKeyLost(hasDatabase = true, hasKeyFile = true) {})
    }

    @Test
    fun `a database without its key, or a key that no longer opens, is lost`() {
        assertTrue(isKeyLost(hasDatabase = true, hasKeyFile = false) {})
        assertTrue(isKeyLost(hasDatabase = true, hasKeyFile = true) { throw AEADBadTagException() })
        assertTrue(isKeyLost(hasDatabase = false, hasKeyFile = true) { throw AEADBadTagException() })
    }

    @Test
    fun `a passing failure of the phone is not taken for a lost key`() {
        assertThrows(ProviderException::class.java) { isKeyLost(hasDatabase = true, hasKeyFile = true) { throw ProviderException() } }
    }
}
