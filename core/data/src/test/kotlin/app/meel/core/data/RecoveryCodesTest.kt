package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.Profile
import app.meel.core.security.Passwords
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A second [Account] over the same database stands for the app after its process ended. */
class RecoveryCodesTest {
    private val database = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
    private val passwords = Passwords()

    @After
    fun close() = database.close()

    private fun account() = Account(database.profile(), passwords)

    private suspend fun saved() = database.profile().get()!!.profile

    private fun hashes(codes: List<String>) = codes.joinToString(" ") { passwords.hashCode(it) }

    @Test
    fun `a new account is saved with its codes`() = runBlocking {
        val account = account()
        account.register(Profile(1, "Asha"))

        assertEquals(hashes(account.freshCodes.value!!), saved().recoveryHashes)
        assertTrue(saved().hasUnconfirmedCodes)
    }

    @Test
    fun `codes that were never confirmed are replaced after the process ended`() = runBlocking {
        account().register(Profile(1, "Asha"))
        val lost = saved().recoveryHashes

        val after = account()
        after.reissueCodes()

        assertNotEquals(lost, saved().recoveryHashes)
        assertEquals(hashes(after.freshCodes.value!!), saved().recoveryHashes)
        assertTrue(saved().hasUnconfirmedCodes)
    }

    @Test
    fun `codes still on screen are not replaced`() = runBlocking {
        val account = account()
        account.register(Profile(1, "Asha"))
        val shown = account.freshCodes.value

        account.reissueCodes()

        assertEquals(shown, account.freshCodes.value)
    }

    @Test
    fun `confirmed codes stay`() = runBlocking {
        val account = account()
        account.register(Profile(1, "Asha"))
        val kept = saved().recoveryHashes

        account.codesSaved()
        account().reissueCodes()

        assertNull(account.freshCodes.value)
        assertFalse(saved().hasUnconfirmedCodes)
        assertEquals(kept, saved().recoveryHashes)
    }
}
