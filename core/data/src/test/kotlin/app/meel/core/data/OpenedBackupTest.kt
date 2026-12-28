package app.meel.core.data

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenedBackupTest {
    private fun packed(json: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(json.encodeToByteArray()) }
        return bytes.toByteArray()
    }

    private fun head(extra: String = "", version: Int = 3) =
        """{"type":"head","version":$version,$extra"profile":{"createdAtMillis":1,"name":"Asha","hasAppLock":true},"zones":[],"stepDays":{"20000":10,"20001":20}}"""

    private fun activity(points: String = "AAAA") =
        """{"type":"activity","activity":{"id":5,"type":"RUN","title":"Run","endedAtMillis":9,"zoneId":"UTC","distanceM":1.0,"movingMillis":4},"points":"$points"}"""

    private val route = """{"type":"route","id":5,"name":"Loop","distanceM":1.0,"points":"AAAA"}"""

    private fun scan(vararg lines: String): OpenedBackup {
        val bytes = packed(lines.joinToString("\n"))
        return scanBackup { bytes.inputStream() }
    }

    @Test
    fun `tells what the file holds`() {
        val opened = scan(head(extra = "\"createdAtMillis\":123,"), activity(), route)
        assertEquals(123L, opened.createdAtMillis)
        assertEquals(listOf(1, 1, 2, 0), listOf(opened.activities, opened.routes, opened.stepDays, opened.zones))
        assertEquals(true, opened.hasAppLock)
    }

    @Test
    fun `a file without a date has none`() = assertNull(scan(head()).createdAtMillis)

    @Test
    fun `a file from a newer app is refused, also when its shape changed`() {
        assertThrows(NewerBackupException::class.java) { scan(head(version = 5)) }
        assertThrows(NewerBackupException::class.java) { scan("""{"type":"something","version":5}""") }
        val document = packed("""{"version":3,"profile":{"createdAtMillis":1,"name":"A"},"zones":[],"activities":[],"stepHours":[]}""")
        assertThrows(NewerBackupException::class.java) { recordsOfDocument(document.inputStream()) }
    }

    @Test
    fun `broken content fails while reading, before anything is restored`() {
        assertThrows(IllegalArgumentException::class.java) { scan(head(), activity(points = "not base64!")) }
        assertThrows(IllegalArgumentException::class.java) { scan(head(), "{\"type\":\"activity\"}") }
        assertThrows(IllegalArgumentException::class.java) { scan(activity(), head()) }
        assertThrows(IllegalArgumentException::class.java) { scan() }
    }
}
