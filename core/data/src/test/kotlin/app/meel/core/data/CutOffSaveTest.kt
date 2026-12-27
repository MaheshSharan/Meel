package app.meel.core.data

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CutOffSaveTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val written = mutableListOf<String>()
    private val deleted = mutableListOf<String>()

    private fun left(previous: String, target: String? = "content://file"): File = temporary.newFolder().apply {
        resolve("previous").writeText(previous)
        if (target != null) resolve("target").writeText(target)
    }

    private fun finish(folder: File, failure: Exception? = null) = finishCutOffSave(
        folder,
        write = { target, previous -> failure?.let { throw it }; written += "$target ${previous.readText()}" },
        delete = { target -> failure?.let { throw it }; deleted += target },
    )

    @Test
    fun `a half made new file is removed`() {
        val folder = left(previous = "")
        assertTrue(finish(folder))
        assertEquals(listOf("content://file"), deleted)
        assertFalse(folder.exists())
    }

    @Test
    fun `an earlier backup is put back`() {
        val folder = left(previous = "earlier")
        assertTrue(finish(folder))
        assertEquals(listOf("content://file earlier"), written)
        assertFalse(folder.exists())
    }

    @Test
    fun `a file that was never touched is left alone`() {
        val folder = left(previous = "earlier", target = null)
        assertTrue(finish(folder))
        assertTrue(written.isEmpty() && deleted.isEmpty())
        assertFalse(folder.exists())
    }

    @Test
    fun `the copy stays for another try only while that can help`() {
        val full = left(previous = "earlier")
        assertFalse(finish(full, IOException("No space")))
        assertTrue(full.resolve("previous").exists())

        val gone = left(previous = "earlier")
        assertTrue(finish(gone, FileNotFoundException()))
        assertFalse(gone.exists())

        val refused = left(previous = "")
        assertTrue(finish(refused, SecurityException()))
        assertFalse(refused.exists())
    }
}
