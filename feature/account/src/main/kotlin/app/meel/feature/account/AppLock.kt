package app.meel.feature.account

/** What the app lock asks for. */
internal enum class LockCheck {
    /** The account password, typed on the login page. */
    PASSWORD,
    /** A fingerprint, with the password as the other way in. */
    FINGERPRINT,
    /** The phone's own fingerprint, PIN or pattern, for an account without a password. */
    SCREEN_LOCK,
    /** Nothing is left to check against, so the lock must not keep its owner out. */
    NONE,
}

internal fun lockCheck(hasPassword: Boolean, hasFingerprint: Boolean, hasScreenLock: Boolean) = when {
    hasPassword -> if (hasFingerprint) LockCheck.FINGERPRINT else LockCheck.PASSWORD
    hasScreenLock -> LockCheck.SCREEN_LOCK
    else -> LockCheck.NONE
}
