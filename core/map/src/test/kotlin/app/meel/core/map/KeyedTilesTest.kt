package app.meel.core.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyedTilesTest {
    @Test
    fun `the cache is emptied when a key is removed or replaced`() {
        assertTrue(mayHoldDroppedKey(setOf("google"), emptySet()))
        assertTrue(mayHoldDroppedKey(setOf("google", "esri"), setOf("google", "other")))
    }

    @Test
    fun `the cache stays while every key it may hold is still in use`() {
        assertFalse(mayHoldDroppedKey(emptySet(), setOf("google")))
        assertFalse(mayHoldDroppedKey(setOf("google"), setOf("google", "esri")))
    }

    @Test
    fun `it is emptied once when nothing was noted before`() {
        assertTrue(mayHoldDroppedKey(null, emptySet()))
    }
}
