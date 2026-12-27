package app.meel.core.data

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FillFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun fill(file: File, content: () -> String, write: (File) -> Unit = { it.copyTo(file, overwrite = true) }) {
        val previous = file.takeIf { it.length() > 0 }?.copyTo(folder.newFile(), overwrite = true)
        fillFile(previous, { folder.newFile().apply { writeText(content()) } }, write, { file.delete() })
    }

    /** Stops halfway the first time, like a full disk. */
    private fun failingOnce(file: File): (File) -> Unit {
        var hasFailed = false
        return { made ->
            val bytes = made.readBytes()
            if (!hasFailed) {
                hasFailed = true
                file.writeBytes(bytes.copyOf(bytes.size / 2))
                throw IOException("No space")
            }
            file.writeBytes(bytes)
        }
    }

    @Test
    fun `writes the content`() {
        val file = folder.newFile()
        fill(file, { "new backup" })
        assertEquals("new backup", file.readText())
    }

    @Test
    fun `a new file is removed when there is nothing to put in it`() {
        val file = folder.newFile()
        assertThrows(IllegalStateException::class.java) { fill(file, { error("no profile") }) }
        assertFalse(file.exists())
    }

    @Test
    fun `no half file stays behind`() {
        val file = folder.newFile()
        assertThrows(IOException::class.java) { fill(file, { "new backup" }, failingOnce(file)) }
        assertFalse(file.exists())
    }

    @Test
    fun `an earlier backup survives a failed write`() {
        val file = folder.newFile().apply { writeText("earlier backup") }
        assertThrows(IOException::class.java) { fill(file, { "new backup" }, failingOnce(file)) }
        assertEquals("earlier backup", file.readText())
    }

    @Test
    fun `an earlier backup is left alone when no new one can be made`() {
        val file = folder.newFile().apply { writeText("earlier backup") }
        assertThrows(IllegalStateException::class.java) { fill(file, { error("no profile") }) }
        assertEquals("earlier backup", file.readText())
    }
}
