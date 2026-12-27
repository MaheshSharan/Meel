package app.meel.core.data

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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

        val away = left(previous = "earlier")
        assertFalse(finish(away, FileNotFoundException()))
        assertTrue(away.resolve("previous").exists())

        val gone = left(previous = "")
        assertTrue(finish(gone, FileNotFoundException()))
        assertFalse(gone.exists())

        val refused = left(previous = "")
        assertTrue(finish(refused, SecurityException()))
        assertFalse(refused.exists())
    }

    private val root by lazy { temporary.newFolder() }
    private var released = 0

    /** A save over [file]. Every write stops halfway while [isFull]. */
    private fun save(file: File, isFull: Boolean = false) = runBlocking {
        saveKeeping(
            root,
            file.path,
            read = { if (file.exists()) file.copyTo(it, overwrite = true) },
            content = { temporary.newFile().apply { writeText("new backup") } },
            write = { made ->
                val text = made.readText()
                file.writeText(if (isFull) text.take(3) else text)
                if (isFull) throw IOException("No space")
            },
            delete = { if (isFull) throw IOException("Not deleted") else file.delete() },
            done = { released++ },
        )
    }

    private fun retry() = finishCutOffSaves(
        root,
        write = { target, previous -> previous.copyTo(File(target), overwrite = true) },
        delete = { File(it).delete() },
        done = { released++ },
    )

    private fun backupFile(text: String) = temporary.newFile().apply { writeText(text) }

    @Test
    fun `a save that works keeps nothing`() {
        val file = backupFile("earlier")
        save(file)
        assertEquals("new backup", file.readText())
        assertTrue(root.list().orEmpty().isEmpty())
        assertEquals(1, released)
    }

    @Test
    fun `when the earlier backup cannot be put back its copy stays for the next start`() {
        val file = backupFile("earlier")
        assertThrows(IOException::class.java) { save(file, isFull = true) }
        assertEquals("earlier", root.listFiles()!!.single().resolve("previous").readText())
        assertEquals(0, released)

        retry()

        assertEquals("earlier", file.readText())
        assertTrue(root.list().orEmpty().isEmpty())
        assertEquals(1, released)
    }

    @Test
    fun `later saves do not overwrite a copy that is still needed`() {
        val first = backupFile("first")
        val second = backupFile("second")
        assertThrows(IOException::class.java) { save(first, isFull = true) }
        assertThrows(IOException::class.java) { save(second, isFull = true) }
        // The first file holds half a backup by now, which must not replace the copy.
        assertThrows(IOException::class.java) { save(first, isFull = true) }
        assertEquals(listOf("first", "second"), root.listFiles()!!.map { it.resolve("previous").readText() }.sorted())

        save(first)

        assertEquals("new backup", first.readText())
        retry()
        assertEquals("new backup", first.readText())
        assertEquals("second", second.readText())
    }

    @Test
    fun `a new file that cannot be removed is removed later`() {
        val file = backupFile("")
        assertThrows(IOException::class.java) { save(file, isFull = true) }
        retry()
        assertFalse(file.exists())
        assertTrue(root.list().orEmpty().isEmpty())
    }

    @Test
    fun `a written file is settled at once, so it is never rolled back`() {
        val steps = mutableListOf<String>()
        fillFile(temporary.newFile(), { temporary.newFile() }, { steps += "written" }, { steps += "deleted" }, { steps += "settled" })
        assertEquals(listOf("written", "settled"), steps)
    }
}
