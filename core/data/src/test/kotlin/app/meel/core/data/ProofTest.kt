package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.Profile
import app.meel.core.security.Passwords
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The refusals only: hashing a password needs native code. */
class ProofTest {
    private val database = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
    private val account = Account(database.profile(), Passwords()) { 0 }

    @After
    fun close() = database.close()

    private suspend fun saved(): Profile = database.profile().get()!!.profile

    @Test
    fun `another Google account cannot add a password`() = runBlocking {
        account.signUpWithGoogle("Asha", "asha@example.com")

        assertEquals(LoginResult.Wrong, account.changePassword(Proof.Google("someone@example.com"), "new password"))
        assertNull(saved().passwordHash)
    }

    @Test
    fun `an existing password is not replaced without it`() = runBlocking {
        account.register(Profile(1, "Asha", email = "asha@example.com", passwordHash = "kept"))

        assertEquals(LoginResult.Wrong, account.changePassword(Proof.Fingerprint, "new password"))
        assertEquals(LoginResult.Wrong, account.changePassword(Proof.Google("asha@example.com"), "new password"))
        assertEquals("kept", saved().passwordHash)
    }

    @Test
    fun `Google is not linked without a password to confirm`() = runBlocking {
        account.register(Profile(1, "Asha"))

        val result = account.linkGoogle("guess") { error("must not be asked") }

        assertEquals(LoginResult.Wrong, result)
        assertNull(saved().email)
    }
}
