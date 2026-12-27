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

    private fun backup(extra: String = "", points: String = "AAAA") = packed(
        """
        {"version":2,$extra"profile":{"createdAtMillis":1,"name":"Asha","hasAppLock":true},"zones":[],"stepHours":[],
        "stepDays":{"20000":10,"20001":20},
        "activities":[{"activity":{"id":5,"type":"RUN","title":"Run","endedAtMillis":9,"zoneId":"UTC","distanceM":1.0,"movingMillis":4},"points":"$points"}],
        "routes":[{"id":5,"name":"Loop","distanceM":1.0,"points":"AAAA"}]}
        """,
    )

    @Test
    fun `tells what the file holds`() {
        val opened = readBackup(backup(extra = "\"createdAtMillis\":123,"))
        assertEquals(123L, opened.createdAtMillis)
        assertEquals(listOf(1, 1, 2, 0), listOf(opened.activities, opened.routes, opened.stepDays, opened.zones))
        assertEquals(true, opened.hasAppLock)
    }

    @Test
    fun `an older file has no date`() = assertNull(readBackup(backup()).createdAtMillis)

    @Test
    fun `broken content fails while reading, before anything is restored`() {
        assertThrows(IllegalArgumentException::class.java) { readBackup(backup(points = "not base64!")) }
        assertThrows(IllegalArgumentException::class.java) { readBackup(packed("{\"version\":2}")) }
    }
}
