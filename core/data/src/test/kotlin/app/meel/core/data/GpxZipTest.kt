package app.meel.core.data

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class GpxZipTest {
    private fun activity(id: Long, hasRoute: Boolean) = Activity(
        id = id, type = ActivityType.RUN, title = "Run", endedAtMillis = id + 1_000, zoneId = "UTC", distanceM = 1.0, movingMillis = 1_000, hasRoute = hasRoute,
    )

    private val points = listOf(TrackPoint(0, 12.9, 77.6, null, 0.0, 0, 0f), TrackPoint(1_000, 12.9001, 77.6, null, 11.0, 1_000, 11f))

    private fun export(zones: List<PrivacyZone>): Pair<Exported, List<String>> = runBlocking {
        val out = ByteArrayOutputStream()
        val result = writeGpxZip(out, listOf(activity(0, true), activity(60_000, false)), zones) { points }
        val names = ZipInputStream(out.toByteArray().inputStream()).use { zip -> generateSequence { zip.nextEntry?.name }.toList() }
        result to names
    }

    @Test
    fun `holds a file for each route and counts the rest`() {
        assertEquals(Exported(1, 1) to listOf("1970-01-01-0000-0.gpx"), export(emptyList()))
    }

    @Test
    fun `leaves out a route that lies wholly in a privacy zone`() {
        assertEquals(Exported(0, 2) to emptyList<String>(), export(listOf(PrivacyZone(1, "Home", 12.9, 77.6, 500))))
    }
}
