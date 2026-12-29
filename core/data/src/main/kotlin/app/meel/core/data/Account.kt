package app.meel.core.data

import android.os.SystemClock
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.security.Passwords
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private const val FREE_TRIES = 5
private const val FIRST_WAIT_MILLIS = 30_000L

sealed interface LoginResult {
    data object Success : LoginResult
    data object Wrong : LoginResult
    data class Wait(val millis: Long) : LoginResult
}

/** How the person shows, again, that the account is theirs before adding a way into it. */
sealed interface Proof {
    data class Password(val password: String) : Proof

    /** Fresh from Google's sign-in sheet. */
    data class Google(val email: String) : Proof

    /** After a fingerprint check by Android. */
    data object Fingerprint : Proof
}

/** Sign-up, login and settings of the one local account. */
@Singleton
class Account internal constructor(
    private val dao: ProfileDao,
    private val passwords: Passwords,
    /** Time since the phone started. Setting the phone's clock does not move it. */
    private val uptime: () -> Long,
) {
    @Inject internal constructor(dao: ProfileDao, passwords: Passwords) : this(dao, passwords, SystemClock::elapsedRealtime)

    private val writes = Mutex()
    /** Held while codes are made or confirmed, so they cannot be replaced halfway. */
    private val issuing = Mutex()
    private val mutableFreshCodes = MutableStateFlow<List<String>?>(null)

    val profile: Flow<Profile?> = dao.observe().map { it?.profile }
    val zones: Flow<List<PrivacyZone>> = dao.zones().map { rows -> rows.map { it.zone } }

    /** Recovery codes to show. Only their hashes are stored, so they are lost with the process. */
    val freshCodes: StateFlow<List<String>?> = mutableFreshCodes.asStateFlow()

    suspend fun current(): Profile? = dao.get()?.profile

    suspend fun signUp(name: String, password: String) {
        val hash = passwords.hash(password)
        register(Profile(System.currentTimeMillis(), name.trim(), passwordHash = hash))
    }

    /** Saves a new account together with its recovery codes, so there is never one without the other. */
    internal suspend fun register(profile: Profile) = issuing.withLock {
        issueCodes { codes -> dao.save(ProfileEntity(profile.withCodes(codes))) }
    }

    suspend fun signUpWithGoogle(name: String, email: String) =
        dao.save(ProfileEntity(Profile(System.currentTimeMillis(), name, email = email)))

    suspend fun logIn(password: String): LoginResult = guarded { profile ->
        profile.passwordHash?.let { passwords.matches(password, it) } == true
    }

    suspend fun logInWithGoogle(email: String): LoginResult = guarded { it.email.equals(email, ignoreCase = true) }

    /** After a fingerprint check by Android. */
    suspend fun unlock() = update { it.signedIn() }

    /** Each code works once. */
    suspend fun resetPassword(code: String, newPassword: String): LoginResult {
        val hash = passwords.hashCode(code)
        val result = guarded { hash in it.recoveryHashes.split(' ') }
        if (result == LoginResult.Success) {
            val passwordHash = passwords.hash(newPassword)
            update { it.copy(passwordHash = passwordHash, recoveryHashes = (it.recoveryHashes.split(' ') - hash).joinToString(" ")) }
        }
        return result
    }

    /** A password can only be replaced with the old one. The first one needs [Proof.Google] or [Proof.Fingerprint]. */
    suspend fun changePassword(proof: Proof, new: String): LoginResult {
        val hasPassword = current()?.passwordHash != null
        if (hasPassword && proof !is Proof.Password) return LoginResult.Wrong
        val result = when (proof) {
            is Proof.Password -> logIn(proof.password)
            is Proof.Google -> logInWithGoogle(proof.email)
            Proof.Fingerprint -> LoginResult.Success.also { unlock() }
        }
        if (result == LoginResult.Success) {
            val hash = passwords.hash(new)
            if (hasPassword) {
                update { it.copy(passwordHash = hash) }
            } else {
                // The first password comes with its recovery codes, in one write.
                issuing.withLock { issueCodes { codes -> update { it.copy(passwordHash = hash).withCodes(codes) } } }
            }
        }
        return result
    }

    /** [chooseEmail] is asked only after the password was right. Null leaves the account as it was. */
    suspend fun linkGoogle(password: String, chooseEmail: suspend () -> String?): LoginResult = logIn(password).also { result ->
        if (result == LoginResult.Success) chooseEmail()?.let { email -> update { it.copy(email = email) } }
    }

    /** Asks for the password: whoever holds new codes can reset it later. */
    suspend fun renewCodes(password: String): LoginResult = logIn(password).also { if (it == LoginResult.Success) replaceCodes() }

    /** Makes new codes when the unconfirmed ones can no longer be shown, because the process ended. */
    suspend fun reissueCodes() = issuing.withLock {
        if (mutableFreshCodes.value == null && current()?.hasUnconfirmedCodes == true) {
            issueCodes { codes -> update { it.withCodes(codes) } }
        }
    }

    suspend fun codesSaved() = issuing.withLock {
        update { it.copy(hasUnconfirmedCodes = false) }
        mutableFreshCodes.value = null
    }

    private suspend fun replaceCodes() = issuing.withLock { issueCodes { codes -> update { it.withCodes(codes) } } }

    /** [store] comes first, so only codes that are saved are ever shown. */
    private suspend fun issueCodes(store: suspend (List<String>) -> Unit) {
        val codes = passwords.newRecoveryCodes()
        store(codes)
        mutableFreshCodes.value = codes
    }

    private fun Profile.withCodes(codes: List<String>) =
        copy(recoveryHashes = codes.joinToString(" ") { passwords.hashCode(it) }, hasUnconfirmedCodes = true)

    suspend fun update(change: (Profile) -> Profile) = writes.withLock {
        dao.get()?.let { dao.save(ProfileEntity(change(it.profile))) } ?: Unit
    }

    suspend fun save(zone: PrivacyZone) = dao.save(PrivacyZoneEntity(zone))

    suspend fun deleteZone(id: Long) = dao.deleteZone(id)

    /** Counts failures. After five, each further miss doubles the wait. */
    private suspend fun guarded(check: suspend (Profile) -> Boolean): LoginResult {
        val profile = current() ?: return LoginResult.Wrong
        val now = uptime()
        val left = waitLeft(profile, now)
        if (left > 0) return LoginResult.Wait(left)
        if (check(profile)) {
            update { it.signedIn() }
            return LoginResult.Success
        }
        val failures = profile.failedLogins + 1
        val wait = waitAfter(failures)
        update { it.copy(failedLogins = failures, lockedUntilMillis = if (wait > 0) now + wait else 0) }
        return if (wait > 0) LoginResult.Wait(wait) else LoginResult.Wrong
    }

    /**
     * What is left of the current wait. A restart sets the time since boot back, which can put the end further away
     * than the whole wait: it then starts over, so restarting never shortens it.
     */
    private suspend fun waitLeft(profile: Profile, now: Long): Long {
        val left = profile.lockedUntilMillis - now
        val wait = waitAfter(profile.failedLogins)
        if (left <= wait) return left.coerceAtLeast(0)
        update { it.copy(lockedUntilMillis = if (wait > 0) now + wait else 0) }
        return wait
    }

    private fun waitAfter(failures: Int): Long =
        if (failures < FREE_TRIES) 0 else FIRST_WAIT_MILLIS shl (failures - FREE_TRIES).coerceAtMost(7)

    private fun Profile.signedIn() = copy(isSignedIn = true, failedLogins = 0, lockedUntilMillis = 0)
}
