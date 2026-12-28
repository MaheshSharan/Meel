package app.meel.core.update

import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.StateFlow

/** Finds, downloads and installs new releases. Builds that a store updates have none. */
interface AppUpdater {
    val state: StateFlow<UpdateState>
    val installedVersion: String

    fun setAutomatic(isOn: Boolean)

    /** The check on opening the app. A failure stays quiet; the next opening tries again. */
    fun checkOnOpen()

    fun check(isAsked: Boolean = true)

    /** Shows the release already found, which needs no network. */
    fun offer()

    /** Downloads what is missing and asks Android to install it. */
    fun install()

    /** Carries on once the person comes back to Meel. */
    fun onReturn()

    /** Shows Android's install question, again if it got lost. */
    fun confirm()

    /** Stops a download or an install and hides the offer until the next check. */
    fun dismiss()
}

@Module
@InstallIn(SingletonComponent::class)
internal interface AppUpdaterModule {
    @BindsOptionalOf
    fun appUpdater(): AppUpdater
}
