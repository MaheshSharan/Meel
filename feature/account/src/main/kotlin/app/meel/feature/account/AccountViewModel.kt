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
            show(account.logInWithGoogle(person.email), context.getString(R.string.account_different_google), onDone)
        }
    }

    fun linkGoogle(activity: Activity, password: String, onDone: () -> Unit) = work {
        var isLinked = false
        val result = account.linkGoogle(password) { googleSignIn?.signIn(activity)?.email.also { isLinked = it != null } }
        show(result, context.getString(R.string.account_wrong_password)) { if (isLinked) onDone() }
    }

    fun logIn(password: String, onDone: () -> Unit) = work { show(account.logIn(password), context.getString(R.string.account_wrong_password), onDone) }

    /** Passes the app lock without typing. It never stands in for logging in. */
    fun unlock(activity: Activity, onDone: () -> Unit) = viewModelScope.launch {
        val me = account.current()?.takeIf { it.hasAppLock && it.isSignedIn } ?: return@launch
        val isPassed = when (activity.lockCheck(me.passwordHash != null)) {
            LockCheck.PASSWORD -> false
            LockCheck.FINGERPRINT -> confirmFingerprint(activity, context.getString(R.string.account_unlock_meel))
            LockCheck.SCREEN_LOCK -> confirmScreenLock(activity, context.getString(R.string.account_unlock_meel))
            LockCheck.NONE -> true
        }
        if (isPassed) {
            account.unlock()
            onDone()
        }
    }

    fun reset(code: String, password: String, onDone: () -> Unit) =
        work { show(account.resetPassword(code, password), context.getString(R.string.account_bad_code), onDone) }

    fun changePassword(old: String, new: String, onDone: () -> Unit) =
        work { show(account.changePassword(Proof.Password(old), new), context.getString(R.string.account_wrong_current), onDone) }

    /** For an account without a password: the fingerprint, or else its Google account, comes first. */
    fun setFirstPassword(activity: Activity, new: String, onDone: () -> Unit) = work {
        val proof = when {
            activity.hasFingerprint() -> Proof.Fingerprint.takeIf { confirmFingerprint(activity, context.getString(R.string.account_confirm_you), context.getString(R.string.account_cancel)) }
            hasGoogle && profile.value?.email != null -> googleSignIn?.signIn(activity)?.let { Proof.Google(it.email) }
            else -> null.also { message.value = context.getString(R.string.account_add_fingerprint) }
        } ?: return@work
        show(account.changePassword(proof, new), context.getString(R.string.account_different_google), onDone)
    }

    /** The new codes show by themselves, see [codes]. */
    fun renewCodes(password: String) = work { show(account.renewCodes(password), context.getString(R.string.account_wrong_password)) {} }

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
            message.value = context.getString(R.string.account_no_gps)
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
            HealthAccess.NOT_ALLOWED -> context.getString(R.string.account_health_not_allowed)
            HealthAccess.UNREACHABLE -> context.getString(R.string.account_health_no_answer)
        }
        if (refusal != null) {
            stepsMessage.value = refusal
            return@work
        }
        readsHealthConnect.value = true
        val days = steps.importHistory()
        stepsMessage.value = when (days) {
            null -> context.getString(R.string.account_health_partial)
            0 -> context.getString(R.string.account_health_empty)
            else -> context.resources.getQuantityString(R.plurals.account_days_brought, days, days)
        }
    }

    /** Opens a real map session first, so a wrong key never gets saved. */
    fun useGoogleMaps(key: String) = work {
        GoogleTiles.open(key, MapLook.STANDARD, isDark = false).onSuccess {
            account.update { it.copy(googleMapsKey = key, mapSource = MapSource.GOOGLE) }
            message.value = context.getString(R.string.account_key_works)
        }.onFailure { message.value = it.message ?: context.getString(R.string.account_google_no_answer) }
    }

    fun deleteZone(id: Long) = viewModelScope.launch { account.deleteZone(id) }

    fun backUp(target: Uri, password: String) {
        message.value = null
        // Typed passwords are not saved, so one is gone if Android ended Meel while the file was being chosen.
        if (password.length < SHORTEST_PASSWORD) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
                .onFailure { Log.w(TAG, "Empty backup file stays: ${it.javaClass.simpleName}") }
            message.value = context.getString(R.string.account_password_again)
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
            message.value = context.getString(R.string.account_password_again)
            return
        }
        opening = work {
            try {
                opened.value = backupTasks.open(source, password)
            } catch (_: WrongPasswordException) {
                Log.w(TAG, "Backup did not open")
                message.value = context.getString(R.string.account_backup_wrong)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Not a backup: ${e.javaClass.simpleName}")
                message.value = context.getString(R.string.account_backup_not_meel)
            } catch (_: NewerBackupException) {
                message.value = context.getString(R.string.account_backup_newer)
            } catch (_: BackupTooLargeException) {
                message.value = context.getString(R.string.account_backup_too_large)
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
            is LoginResult.Wait -> {
                val seconds = ((result.millis + 999) / 1_000).toInt()
                context.resources.getQuantityString(R.plurals.account_wait_seconds, seconds, seconds)
            }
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
                message.value = context.getString(R.string.account_did_not_work, e.localizedMessage ?: e.javaClass.simpleName)
            } finally {
                isBusy.value = false
            }
        }
    }
}
