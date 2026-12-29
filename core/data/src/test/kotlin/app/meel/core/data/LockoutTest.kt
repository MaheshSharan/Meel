package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.Profile
import app.meel.core.security.Passwords
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val EMAIL = "asha@example.com"

/** Tries go through the Google sign-in, which counts them like a password but needs no native hashing. */
class LockoutTest {
    private val database = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
    private var uptime = 1_000_000L
    private val account = Account(database.profile(), Passwords()) { uptime }

    @Before
    fun signUp() = runBlocking { account.signUpWithGoogle("Asha", EMAIL) }

    @After
    fun close() = database.close()

    private suspend fun saved(): Profile = database.profile().get()!!.profile

    private suspend fun right() = account.logInWithGoogle(EMAIL)

    private suspend fun miss(times: Int = 1): LoginResult {
        var result: LoginResult = LoginResult.Success
        repeat(times) { result = account.logInWithGoogle("someone@example.com") }
        return result
    }

    @Test
    fun `the fifth miss starts a wait that holds back even the right answer`() = runBlocking {
        assertEquals(LoginResult.Wrong, miss(4))
        assertEquals(LoginResult.Wait(30_000), miss())

        uptime += 10_000
        assertEquals(LoginResult.Wait(20_000), right())

        uptime += 20_000
        assertEquals(LoginResult.Success, right())
        assertEquals(0, saved().failedLogins)
    }

    @Test
    fun `each further miss doubles the wait, up to 64 minutes`() = runBlocking {
        miss(5)
        uptime += 30_000
        assertEquals(LoginResult.Wait(60_000), miss())

        repeat(10) {
            uptime += 3_840_000
            miss()
        }
        assertEquals(LoginResult.Wait(3_840_000), right())
    }

    @Test
    fun `a restart of the phone starts the wait over`() = runBlocking {
        miss(5)

        uptime = 5_000
        assertEquals(LoginResult.Wait(30_000), right())

        uptime += 30_000
        assertEquals(LoginResult.Success, right())
    }

    @Test
    fun `fingerprint unlock ends the wait`() = runBlocking {
        miss(5)

        account.unlock()

        assertEquals(0L, saved().lockedUntilMillis)
        assertEquals(LoginResult.Wrong, miss())
    }
}
