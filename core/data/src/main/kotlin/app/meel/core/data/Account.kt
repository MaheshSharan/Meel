package app.meel.core.data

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
    data class Wait(val untilMillis: Long) : LoginResult
}

/** Sign-up, login and settings of the one local account. */
@Singleton
class Account @Inject internal constructor(private val dao: ProfileDao, private val passwords: Passwords) {
    private val writes = Mutex()
    private val mutableFreshCodes = MutableStateFlow<List<String>?>(null)

    val profile: Flow<Profile?> = dao.observe().map { it?.profile }
    val zones: Flow<List<PrivacyZone>> = dao.zones().map { rows -> rows.map { it.zone } }

    /** Recovery codes to show once. Only their hashes are stored. */
    val freshCodes: StateFlow<List<String>?> = mutableFreshCodes.asStateFlow()

    suspend fun current(): Profile? = dao.get()?.profile

    suspend fun signUp(name: String, password: String) {
        val hash = passwords.hash(password)
        dao.save(ProfileEntity(Profile(System.currentTimeMillis(), name.trim(), passwordHash = hash)))
        issueCodes()
    }

    suspend fun signUpWithGoogle(name: String, email: String) =
        dao.save(ProfileEntity(Profile(System.currentTimeMillis(), name, email = email)))

    suspend fun logIn(password: String): LoginResult = guarded { profile ->
        profile.passwordHash?.let { passwords.matches(password, it) } == true
    }

    suspend fun logInWithGoogle(email: String): LoginResult = guarded { it.email.equals(email, ignoreCase = true) }

    /** After a fingerprint check by Android. */
    suspend fun unlock() = update { it.copy(isSignedIn = true, failedLogins = 0) }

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

    suspend fun changePassword(old: String, new: String): LoginResult {
        val hasPassword = current()?.passwordHash != null
        val result = if (hasPassword) logIn(old) else LoginResult.Success
        if (result == LoginResult.Success) {
            val hash = passwords.hash(new)
            update { it.copy(passwordHash = hash) }
            if (!hasPassword) issueCodes()
        }
        return result
    }

    /** Asks for the password: whoever holds new codes can reset it later. */
    suspend fun renewCodes(password: String): LoginResult = logIn(password).also { if (it == LoginResult.Success) issueCodes() }

    private suspend fun issueCodes() {
        val codes = passwords.newRecoveryCodes()
        update { profile -> profile.copy(recoveryHashes = codes.joinToString(" ") { passwords.hashCode(it) }) }
        mutableFreshCodes.value = codes
    }

    fun codesSaved() {
        mutableFreshCodes.value = null
    }

    suspend fun update(change: (Profile) -> Profile) = writes.withLock {
        dao.get()?.let { dao.save(ProfileEntity(change(it.profile))) } ?: Unit
    }

    suspend fun save(zone: PrivacyZone) = dao.save(PrivacyZoneEntity(zone))

    suspend fun deleteZone(id: Long) = dao.deleteZone(id)

    /** Counts failures. After five, each further miss doubles the wait. */
    private suspend fun guarded(check: suspend (Profile) -> Boolean): LoginResult {
        val profile = current() ?: return LoginResult.Wrong
        val now = System.currentTimeMillis()
        if (profile.lockedUntilMillis > now) return LoginResult.Wait(profile.lockedUntilMillis)
        if (check(profile)) {
            update { it.copy(isSignedIn = true, failedLogins = 0, lockedUntilMillis = 0) }
            return LoginResult.Success
        }
        val failures = profile.failedLogins + 1
        val wait = if (failures < FREE_TRIES) 0 else FIRST_WAIT_MILLIS shl (failures - FREE_TRIES).coerceAtMost(7)
        update { it.copy(failedLogins = failures, lockedUntilMillis = if (wait > 0) now + wait else 0) }
        return if (wait > 0) LoginResult.Wait(now + wait) else LoginResult.Wrong
    }
}
