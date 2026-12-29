package app.meel

import app.meel.core.model.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GateTest {
    private val locking = Profile(1, "Asha", hasAppLock = true, isSetUp = true)

    private fun state(profile: Profile, isUnlocked: Boolean, wasInside: Boolean) = rootState(profile, false, isUnlocked, wasInside)

    @Test
    fun `a locked app that was not entered asks for the login`() {
        val state = state(locking, isUnlocked = false, wasInside = false)

        assertEquals(Gate.LOGIN, state.gate)
        assertFalse(state.isCovered)
    }

    @Test
    fun `a lock after entering covers the screen and keeps it`() {
        val open = state(locking, isUnlocked = false, wasInside = true)
        val setup = state(locking.copy(isSetUp = false), isUnlocked = false, wasInside = true)

        assertEquals(Gate.OPEN, open.gate)
        assertEquals(Gate.SETUP, setup.gate)
        assertTrue(open.isCovered && setup.isCovered)
        assertFalse(state(locking, isUnlocked = true, wasInside = true).isCovered)
    }

    @Test
    fun `logging out leaves the screen`() {
        assertEquals(Gate.LOGIN, state(locking.copy(isSignedIn = false), isUnlocked = false, wasInside = true).gate)
    }
}
