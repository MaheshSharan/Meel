package app.meel.feature.account

import android.app.Activity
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

internal suspend fun confirmFingerprint(activity: Activity, title: String, dismiss: String = "Use password"): Boolean = suspendCancellableCoroutine { answer ->
    val cancel = CancellationSignal()
    answer.invokeOnCancellation { cancel.cancel() }
    BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setNegativeButton(dismiss, activity.mainExecutor) { _, _ -> if (answer.isActive) answer.resume(false) }
        .build()
        .authenticate(
            cancel, activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (answer.isActive) answer.resume(true)
                }

                override fun onAuthenticationError(code: Int, text: CharSequence) {
                    if (answer.isActive) answer.resume(false)
                }
            },
        )
}
