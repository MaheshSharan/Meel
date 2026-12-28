package app.meel

import app.meel.core.model.Profile

enum class Gate { LOADING, WELCOME, CODES, LOGIN, SETUP, OPEN }

/** [isCovered] means the app lock is up over a screen that stays as it was underneath. */
data class RootState(val gate: Gate = Gate.LOADING, val profile: Profile? = null, val isCovered: Boolean = false) {
    /** Past the login, so there may be something on screen that must not be thrown away. */
    val isInside get() = gate == Gate.CODES || gate == Gate.SETUP || gate == Gate.OPEN
}

/** The app lock replaces the screen with the login only before anything was shown; later it covers it. */
internal fun rootState(profile: Profile?, hasFreshCodes: Boolean, isUnlocked: Boolean, wasInside: Boolean): RootState {
    val isLocked = profile != null && profile.hasAppLock && !isUnlocked
    val gate = when {
        profile == null -> Gate.WELCOME
        !profile.isSignedIn || isLocked && !wasInside -> Gate.LOGIN
        hasFreshCodes || profile.hasUnconfirmedCodes -> Gate.CODES
        !profile.isSetUp -> Gate.SETUP
        else -> Gate.OPEN
    }
    return RootState(gate, profile, isCovered = isLocked && gate != Gate.LOGIN)
}
