package app.meel.core.security

import android.app.Activity
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

class GooglePerson(val name: String, val email: String)

/** Signing in with Google. Only builds that were given an OAuth web client id have it. */
interface GoogleSignIn {
    /** Null when the person closes the sheet. */
    suspend fun signIn(activity: Activity): GooglePerson?
}

@Module
@InstallIn(SingletonComponent::class)
internal interface GoogleSignInOption {
    @BindsOptionalOf
    fun googleSignIn(): GoogleSignIn
}
