package app.meel.core.update

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "Update"
private const val CHECK_EVERY_MILLIS = 6 * 60 * 60 * 1_000L

/**
 * Finds, downloads and installs new releases. It outlives the screens, so a download carries on
 * while the person moves around and Android's answer has somewhere to go.
 */
@Singleton
class Updater @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val client: ReleaseClient,
    private val installer: ApkInstaller,
    private val preferences: UpdatePreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var checking: Job? = null
    private var installing: Job? = null

    /** The install handed to Android, null when there is none or the person has stopped it. */
    @Volatile private var session: Int? = null
    private var question: Intent? = null
    private var isQuestionShown = false
    private val mutable = MutableStateFlow(UpdateState(isAutomatic = preferences.isAutomatic))
    val state = mutable.asStateFlow()

    val installedVersion: String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private val apk get() = File(context.cacheDir, "update.apk")

    fun setAutomatic(isOn: Boolean) {
        preferences.isAutomatic = isOn
        mutable.update { it.copy(isAutomatic = isOn) }
    }

    /** The check on opening the app. A failure stays quiet; the next opening tries again. */
    fun checkOnOpen() {
        val since = System.currentTimeMillis() - preferences.checkedAtMillis
        // A development build has another app id, so a release cannot replace it.
        val isDevelopment = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        // A negative time means the clock was set back.
        if (!isDevelopment && preferences.isAutomatic && since !in 0 until CHECK_EVERY_MILLIS) check(isAsked = false)
    }

    fun check(isAsked: Boolean = true) {
        // A check must not reset an install that is under way.
        if (checking?.isActive == true || installing?.isActive == true) return
        checking = scope.launch {
            mutable.update { it.copy(check = CheckResult.CHECKING) }
            try {
                val found = client.latest()?.takeIf { isNewer(it.version, installedVersion) }
                preferences.checkedAtMillis = System.currentTimeMillis()
                val isSame = found != null && found == mutable.value.release
                // Whatever was downloaded for another release is installed by now, or out of date.
                if (!isSame) withContext(Dispatchers.IO) { apk.delete() }
                mutable.update {
                    it.copy(
                        check = if (found == null) CheckResult.UP_TO_DATE else CheckResult.NONE,
                        release = found, step = if (isSame) it.step else InstallStep.Offered, isOffering = found != null,
                    )
                }
            } catch (e: IOException) {
                checkFailed(e, isAsked)
            } catch (e: IllegalArgumentException) {
                checkFailed(e, isAsked)
            }
        }
    }

    private fun checkFailed(cause: Exception, isAsked: Boolean) {
        Log.w(TAG, "Check failed: ${cause.javaClass.simpleName} ${cause.message.orEmpty().take(80)}")
        mutable.update { it.copy(check = if (isAsked) CheckResult.FAILED else CheckResult.NONE) }
    }

    /** Shows the release already found, which needs no network. */
    fun offer() = mutable.update { it.copy(isOffering = it.release != null) }

    /** Downloads what is missing and asks Android to install it. */
    fun install() {
        val release = mutable.value.release ?: return
        if (installing?.isActive == true) return
        abandonInstall()
        // The running check may replace the release this would download.
        checking?.cancel()
        mutable.update { if (it.check == CheckResult.CHECKING) it.copy(check = CheckResult.NONE) else it }
        installing = scope.launch {
            try {
                if (!withContext(Dispatchers.IO) { apk.length() == release.sizeBytes }) download(release)
                if (!withContext(Dispatchers.IO) { installer.isSameApp(apk) }) return@launch fail("This download is for a different build of Meel.")
                // Android does not let an app in the background show the install question.
                if (!isInFront()) return@launch step(InstallStep.Offered)
                if (!installer.isAllowed()) {
                    step(InstallStep.NeedsPermission)
                    if (!installer.openPermissionSettings()) fail("Allow installs from Meel in your phone's settings, then try again.")
                    return@launch
                }
                step(InstallStep.Installing)
                handOver()
            } catch (e: IOException) {
                Log.w(TAG, "Download failed: ${e.message.orEmpty().take(80)}")
                withContext(Dispatchers.IO) { apk.delete() }
                fail("The update could not be downloaded. Check your connection and free space.")
            } catch (e: SecurityException) {
                Log.w(TAG, "Install refused: ${e.javaClass.simpleName}")
                fail("Your phone blocked the install.")
            }
        }
    }

    /** The checked file is kept when this fails, so trying again needs no new download. */
    private suspend fun handOver() {
        try {
            installer.install(apk) { session = it }
        } catch (e: IOException) {
            Log.w(TAG, "Install failed: ${e.message.orEmpty().take(80)}")
            fail("The update could not be installed. Check your free space.")
        }
    }

    private fun isInFront(): Boolean {
        val own = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return own.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    /** Only a fully checked file is given the final name, so a half download is never installed. */
    private suspend fun download(release: Release) {
        step(InstallStep.Downloading(0f))
        // Its own file each time, so a cancelled download cannot touch the next one.
        val part = withContext(Dispatchers.IO) {
            // Left behind when Meel was closed during a download.
            context.cacheDir.listFiles { file -> file.extension == "part" }?.forEach { it.delete() }
            File.createTempFile("update", ".part", context.cacheDir)
        }
        val job = currentCoroutineContext().job
        try {
            // A read that returns after Cancel must not bring the progress back.
            client.download(release, part) { if (job.isActive) step(InstallStep.Downloading(it)) }
            if (!part.renameTo(apk)) throw IOException("Download could not be stored")
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { part.delete() }
        }
    }

    /** Carries on once the person comes back to Meel. */
    fun onReturn() {
        if (mutable.value.step == InstallStep.NeedsPermission && installer.isAllowed()) install()
        // Only once by itself: closing Android's question also brings Meel back to the front.
        if (mutable.value.step == InstallStep.Confirming && !isQuestionShown) confirm()
    }

    /** Shows Android's install question, again if it got lost. */
    fun confirm() {
        val intent = question ?: return
        isQuestionShown = true
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No screen for the install question: ${e.javaClass.simpleName}")
            abandonInstall()
            fail("Android could not start the install.")
        }
    }

    /** Stops a download or an install and hides the offer until the next check. */
    fun dismiss() {
        installing?.cancel()
        abandonInstall()
        mutable.update { it.copy(isOffering = false, step = InstallStep.Offered) }
    }

    internal fun onConfirmationNeeded(id: Int, intent: Intent) {
        // Stopped by the person, or left over from before Meel was restarted.
        if (id != session) return installer.abandon(id)
        question = intent
        isQuestionShown = false
        step(InstallStep.Confirming)
        // Android does not let an app in the background show it, so it waits for onReturn.
        if (isInFront()) confirm()
    }

    internal fun onInstallEnded(id: Int, failure: String?) {
        if (id != session) return
        session = null
        question = null
        step(if (failure == null) InstallStep.Offered else InstallStep.Failed(failure))
    }

    private fun abandonInstall() {
        session?.let(installer::abandon)
        session = null
        question = null
    }

    private fun fail(reason: String) = step(InstallStep.Failed(reason))

    private fun step(step: InstallStep) = mutable.update { it.copy(step = step) }
}
