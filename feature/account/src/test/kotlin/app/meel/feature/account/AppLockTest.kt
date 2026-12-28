package app.meel.feature.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockTest {
    @Test
    fun `an account with a password is asked for it or a fingerprint`() {
        assertEquals(LockCheck.FINGERPRINT, lockCheck(hasPassword = true, hasFingerprint = true, hasScreenLock = true))
        assertEquals(LockCheck.PASSWORD, lockCheck(hasPassword = true, hasFingerprint = false, hasScreenLock = false))
    }

    @Test
    fun `without a password the phone's screen lock is enough`() {
        assertEquals(LockCheck.SCREEN_LOCK, lockCheck(hasPassword = false, hasFingerprint = false, hasScreenLock = true))
        assertEquals(LockCheck.SCREEN_LOCK, lockCheck(hasPassword = false, hasFingerprint = true, hasScreenLock = true))
    }

    @Test
    fun `nothing to check against never locks the owner out`() {
        assertEquals(LockCheck.NONE, lockCheck(hasPassword = false, hasFingerprint = false, hasScreenLock = false))
    }
}
