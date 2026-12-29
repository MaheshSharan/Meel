package app.meel.feature.activities

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val MINUTE = 60_000L

class SharingTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `only exports an hour away from now are removed`() {
        val now = 1_000_000_000_000L
        fun export(name: String, age: Long) = folder.newFile(name).setLastModified(now - age)
        export("new.png", MINUTE)
        export("old.gpx", 61 * MINUTE)
        export("from-a-clock-ahead.gpx", -61 * MINUTE)

        deleteStale(folder.root, now)

        assertEquals(listOf("new.png"), folder.root.list()!!.toList())
    }
}
