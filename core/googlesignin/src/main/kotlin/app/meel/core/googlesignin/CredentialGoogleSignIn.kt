package app.meel.core.googlesignin

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import app.meel.core.security.GooglePerson
import app.meel.core.security.GoogleSignIn
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Inject

/** The answer comes straight from Play services on this phone. */
internal class CredentialGoogleSignIn @Inject constructor() : GoogleSignIn {
    override suspend fun signIn(activity: Activity): GooglePerson? = try {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).setNonce(UUID.randomUUID().toString()).build()
        val answer = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option)))
        val token = GoogleIdTokenCredential.createFrom(answer.credential.data)
        GooglePerson(token.givenName ?: token.displayName ?: "Runner", token.id)
    } catch (_: GetCredentialCancellationException) {
        null
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface CredentialGoogleSignInModule {
    @Binds
    fun googleSignIn(signIn: CredentialGoogleSignIn): GoogleSignIn
}
