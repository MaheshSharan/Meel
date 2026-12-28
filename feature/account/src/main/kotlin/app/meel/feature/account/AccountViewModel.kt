package app.meel.feature.account

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.BackupTasks
import app.meel.core.data.BackupTooLargeException
import app.meel.core.data.LoginResult
import app.meel.core.data.NewerBackupException
import app.meel.core.data.OpenedBackup
import app.meel.core.data.Proof
import app.meel.core.map.GoogleTiles
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.security.GoogleSignIn
import app.meel.core.security.WrongPasswordException
import app.meel.core.sensors.HealthAccess
import app.meel.core.sensors.HealthConnect
import app.meel.core.sensors.LocationSource
import app.meel.core.sensors.StepTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds

private const val TAG = "AccountViewModel"

/** Shared by every account screen: one busy flag, one message. */
@HiltViewModel
class AccountViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val backupTasks: BackupTasks,
    private val location: LocationSource,
    private val healthConnect: HealthConnect,
    private val steps: StepTracker,
    googleSignIn: Optional<GoogleSignIn>,
) : ViewModel() {
    private val googleSignIn = googleSignIn.getOrNull()
    val hasGoogle = this.googleSignIn != null
    val hasHealthConnect = healthConnect.isAvailable
    /** Apart from [message], which the login screens also show. */
    val stepsMessage = MutableStateFlow<String?>(null)
    val healthPermissions get() = healthConnect.permissions
    val readsHealthConnect = MutableStateFlow(false)

    val profile = account.profile.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val zones = account.zones.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val codes = account.freshCodes
    val isBusy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    /** Saving or restoring a backup, which carries on without this screen. */
    val backupWork = backupTasks.state

    /** A message belongs to the form that caused it, so it goes when another one is opened. */
    fun clearMessage() {
        message.value = null
    }

    fun signUp(name: String, password: String) = work { account.signUp(name, password) }

    /** Signs up when there is no account yet, otherwise logs in. */
    fun google(activity: Activity, onDone: () -> Unit = {}) = work {
        val person = googleSignIn?.signIn(activity) ?: return@work
        if (account.current() == null) {
            account.signUpWithGoogle(person.name, person.email)
            onDone()
        } else {
            show(account.logInWithGoogle(person.email), "That is a different Google account", onDone)
        }
    }

    fun linkGoogle(activity: Activity, password: String, onDone: () -> Unit) = work {
        var isLinked = false
        val result = account.linkGoogle(password) { googleSignIn?.signIn(activity)?.email.also { isLinked = it != null } }
        show(result, "Wrong password") { if (isLinked) onDone() }
    }

    fun logIn(password: String, onDone: () -> Unit) = work { show(account.logIn(password), "Wrong password", onDone) }

    /** Passes the app lock without typing. It never stands in for logging in. */
    fun unlock(activity: Activity, onDone: () -> Unit) = viewModelScope.launch {
        val me = account.current()?.takeIf { it.hasAppLock && it.isSignedIn } ?: return@launch
        val isPassed = when (activity.lockCheck(me.passwordHash != null)) {
            LockCheck.PASSWORD -> false
            LockCheck.FINGERPRINT -> confirmFingerprint(activity, "Unlock Meel")
            LockCheck.SCREEN_LOCK -> confirmScreenLock(activity, "Unlock Meel")
            LockCheck.NONE -> true
        }
        if (isPassed) {
            account.unlock()
            onDone()
        }
    }

    fun reset(code: String, password: String, onDone: () -> Unit) =
        work { show(account.resetPassword(code, password), "That code is not valid or was used before", onDone) }

    fun changePassword(old: String, new: String, onDone: () -> Unit) =
        work { show(account.changePassword(Proof.Password(old), new), "Your current password is wrong", onDone) }

    /** For an account without a password: the fingerprint, or else its Google account, comes first. */
    fun setFirstPassword(activity: Activity, new: String, onDone: () -> Unit) = work {
        val proof = when {
            activity.hasFingerprint() -> Proof.Fingerprint.takeIf { confirmFingerprint(activity, "Confirm it is you", "Cancel") }
            hasGoogle && profile.value?.email != null -> googleSignIn?.signIn(activity)?.let { Proof.Google(it.email) }
            else -> null.also { message.value = "Add a fingerprint in the phone's settings first" }
        } ?: return@work
        show(account.changePassword(proof, new), "That is a different Google account", onDone)
    }

    /** The new codes show by themselves, see [codes]. */
    fun renewCodes(password: String) = work { show(account.renewCodes(password), "Wrong password") {} }

    fun codesSaved() = viewModelScope.launch { account.codesSaved() }

    fun reissueCodes() = viewModelScope.launch { account.reissueCodes() }

    fun update(change: (Profile) -> Profile) = viewModelScope.launch { account.update(change) }

    fun logOut() = update { it.copy(isSignedIn = false) }

    /** Android clears the database, the keys and every file, then closes the app. */
    fun deleteAccount() {
        context.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
    }

    fun addZoneHere(name: String, radiusM: Int, onDone: () -> Unit) = work {
        val here = withTimeoutOrNull(20.seconds) { location.positions.firstOrNull { it.accuracy < 50 } }
        if (here == null) {
            message.value = "No GPS position yet. Try again outside."
        } else {
            account.save(PrivacyZone(System.currentTimeMillis(), name, here.latitude, here.longitude, radiusM))
            onDone()
        }
    }

    fun checkHealthConnect() = viewModelScope.launch { readsHealthConnect.value = healthConnect.access() == HealthAccess.ALLOWED }

    fun importSteps() = work {
        stepsMessage.value = null
        steps.sync()
        val refusal = when (healthConnect.access()) {
            HealthAccess.ALLOWED -> null
            HealthAccess.NOT_ALLOWED -> "Health Connect was not allowed"
            HealthAccess.UNREACHABLE -> "Health Connect did not answer. Try again."
        }
        if (refusal != null) {
            stepsMessage.value = refusal
            return@work
        }
        readsHealthConnect.value = true
        val days = steps.importHistory()
        stepsMessage.value = when (days) {
            null -> "Not all steps could be read from Health Connect. Try again."
            0 -> "Health Connect holds no steps yet. Meel checks again each time you open it."
            1 -> "1 day of steps brought in"
            else -> "$days days of steps brought in"
        }
    }

    /** Opens a real map session first, so a wrong key never gets saved. */
    fun useGoogleMaps(key: String) = work {
        GoogleTiles.open(key, MapLook.STANDARD, isDark = false).onSuccess {
            account.update { it.copy(googleMapsKey = key, mapSource = MapSource.GOOGLE) }
            message.value = "Key works. Meel now shows Google Maps."
        }.onFailure { message.value = it.message ?: "Google did not answer" }
    }

    fun deleteZone(id: Long) = viewModelScope.launch { account.deleteZone(id) }

    fun backUp(target: Uri, password: String) {
        message.value = null
        // Typed passwords are not saved, so one is gone if Android ended Meel while the file was being chosen.
        if (password.length < SHORTEST_PASSWORD) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
                .onFailure { Log.w(TAG, "Empty backup file stays: ${it.javaClass.simpleName}") }
            message.value = "Enter the password again"
            return
        }
        backupTasks.save(target, password)
    }

    fun backupResultSeen() = backupTasks.resultSeen()

    /** The backup that was picked and read, until the person says whether to restore it. */
    val opened = MutableStateFlow<OpenedBackup?>(null)

    private var opening: Job? = null

    fun openBackup(source: Uri, password: String) {
        if (password.isEmpty()) {
            message.value = "Enter the password again"
            return
        }
        opening = work {
            try {
                opened.value = backupTasks.open(source, password)
            } catch (_: WrongPasswordException) {
                Log.w(TAG, "Backup did not open")
                message.value = "Wrong password, or the file is damaged"
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Not a backup: ${e.javaClass.simpleName}")
                message.value = "This is not a Meel backup"
            } catch (_: NewerBackupException) {
                message.value = "This backup was made by a newer Meel. Update the app, then restore it."
            } catch (_: BackupTooLargeException) {
                message.value = "This file is too large to restore on this phone."
            }
        }
    }

    fun restore(chosen: OpenedBackup) {
        message.value = null
        backupTasks.restore(chosen)
    }

    /** Closes the question. The dialog does this before either answer. */
    fun dropBackup() {
        opened.value = null
    }

    fun discardBackup() = backupTasks.discard()

    /** The restore page was left, so what was picked there is given up. A restore that runs carries on. */
    fun leaveRestore() {
        opening?.cancel()
        dropBackup()
        discardBackup()
    }

    private fun show(result: LoginResult, wrong: String, onDone: () -> Unit) {
        message.value = when (result) {
            LoginResult.Success -> null
            LoginResult.Wrong -> wrong
            is LoginResult.Wait -> "Too many tries. Wait ${(result.millis + 999) / 1_000} seconds."
        }
        if (result == LoginResult.Success) onDone()
    }

    private fun work(block: suspend () -> Unit): Job? {
        if (isBusy.value) return null
        isBusy.value = true
        message.value = null
        return viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // storage or Play services trouble: say it, keep the screen
                Log.w(TAG, "Account work failed: ${e.javaClass.simpleName}")
                message.value = "That did not work: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                isBusy.value = false
            }
        }
    }
}
