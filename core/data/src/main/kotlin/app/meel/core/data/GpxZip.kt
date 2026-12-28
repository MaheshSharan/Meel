package app.meel.core.data

import app.meel.core.model.Activity
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** How many activities went into an export, and how many had no route to put in. */
data class Exported(val written: Int, val withoutRoute: Int)

/**
 * A zip with one GPX file for each activity that has a route outside the privacy [zones], which are cut out as in any
 * other exported file. Closes [out].
 */
suspend fun writeGpxZip(out: OutputStream, activities: List<Activity>, zones: List<PrivacyZone>, points: suspend (Long) -> List<TrackPoint>): Exported =
    withContext(Dispatchers.IO) {
        var written = 0
        ZipOutputStream(out.buffered()).use { zip ->
            activities.forEach { activity ->
                ensureActive()
                val track = if (activity.hasRoute) points(activity.id) else emptyList()
                if (track.outside(zones).isEmpty()) return@forEach
                zip.putNextEntry(ZipEntry(entryName(activity)))
                zip.write(Gpx.write(activity, track, zones).encodeToByteArray())
                zip.closeEntry()
                written++
            }
        }
        Exported(written, activities.size - written)
    }

/** The day and time it started, and its id so that no two files share a name. */
private fun entryName(activity: Activity): String {
    val start = Instant.ofEpochMilli(activity.startedAtMillis).atZone(ZoneId.of(activity.zoneId))
    return "${DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT).format(start)}-${activity.id}.gpx"
}
