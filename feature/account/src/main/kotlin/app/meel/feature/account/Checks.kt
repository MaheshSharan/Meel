package app.meel.feature.account

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

internal val hasGoogle get() = BuildConfig.GOOGLE_CLIENT_ID.isNotEmpty()

internal class GooglePerson(val name: String, val email: String)

/** Null when the person closes the sheet. The answer comes straight from Play services on this phone. */
internal suspend fun signInWithGoogle(activity: Activity): GooglePerson? = try {
    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).setNonce(UUID.randomUUID().toString()).build()
    val answer = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option)))
    val token = GoogleIdTokenCredential.createFrom(answer.credential.data)
    GooglePerson(token.givenName ?: token.displayName ?: "Runner", token.id)
} catch (_: GetCredentialCancellationException) {
    null
}

@Suppress("DEPRECATION") // the only check that exists on Android 10
internal fun Context.hasFingerprint(): Boolean {
    val manager = getSystemService(BiometricManager::class.java) ?: return false
    val result = if (Build.VERSION.SDK_INT >= 30) manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) else manager.canAuthenticate()
    return result == BiometricManager.BIOMETRIC_SUCCESS
}

internal fun Context.hasScreenLock() = getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

internal fun Context.lockCheck(hasPassword: Boolean) = lockCheck(hasPassword, hasFingerprint(), hasScreenLock())

internal suspend fun confirmFingerprint(activity: Activity, title: String, dismiss: String = "Use password"): Boolean =
    confirm(activity, title) { answer -> setNegativeButton(dismiss, activity.mainExecutor) { _, _ -> answer(false) } }

/** Fingerprint, PIN or pattern, whichever opens the phone. Android allows no button of our own beside it. */
@Suppress("DEPRECATION") // the only way that exists on Android 10
internal suspend fun confirmScreenLock(activity: Activity, title: String): Boolean = confirm(activity, title) {
    if (Build.VERSION.SDK_INT >= 30) {
        setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        setDeviceCredentialAllowed(true)
    }
}

private suspend fun confirm(activity: Activity, title: String, choose: BiometricPrompt.Builder.((Boolean) -> Unit) -> Unit): Boolean =
    suspendCancellableCoroutine { answer ->
        val cancel = CancellationSignal()
        answer.invokeOnCancellation { cancel.cancel() }
        val finish = { passed: Boolean -> if (answer.isActive) answer.resume(passed) }
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .apply { choose(finish) }
            .build()
            .authenticate(
                cancel, activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = finish(true)

                    override fun onAuthenticationError(code: Int, text: CharSequence) = finish(false)
                },
            )
    }
