package app.meel.core.data

import android.util.Xml
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import app.meel.core.model.takeWhole
import app.meel.core.tracking.Analysis
import app.meel.core.tracking.Geo
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** Points that are outside every privacy zone. */
fun List<TrackPoint>.outside(zones: List<PrivacyZone>): List<TrackPoint> = filterNot { it.isInside(zones) }

private fun TrackPoint.isInside(zones: List<PrivacyZone>) =
    zones.any { Geo.distance(latitude, longitude, it.latitude, it.longitude) <= it.radiusM }

object Gpx {
    private const val WALK_BELOW_MPS = 1.9
    private const val STILL_MPS = 0.5
    private const val MAX_POINTS = 200_000
    private const val LEAST_GAP_MILLIS = 60_000L
    private const val GAP_STEPS = 10
    private const val LEAST_PAUSE_MILLIS = 5_000L

    /** Points inside a privacy zone are left out. No line is drawn across them or across a pause. */
    fun write(activity: Activity, points: List<TrackPoint>, zones: List<PrivacyZone> = emptyList()): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Meel\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("<trk><name>${escape(activity.title)}</name>")
        append("<type>${if (activity.type == ActivityType.RUN) "running" else "walking"}</type>\n")
        segments(points, zones).forEach { segment ->
            append("<trkseg>\n")
            segment.forEach {
                append("<trkpt lat=\"${it.latitude}\" lon=\"${it.longitude}\">")
                it.altitudeM?.let { altitude -> append("<ele>$altitude</ele>") }
                append("<time>${Instant.ofEpochMilli(it.atMillis)}</time></trkpt>\n")
            }
            append("</trkseg>\n")
        }
        append("</trk></gpx>\n")
    }

    /**
     * The stretches that are joined up on a map. A pause shows as time that passed without moving time or distance,
     * which tells it from standing still in an automatic pause, where the points keep coming.
     */
    private fun segments(points: List<TrackPoint>, zones: List<PrivacyZone>): List<List<TrackPoint>> {
        val segments = mutableListOf<MutableList<TrackPoint>>()
        var last: TrackPoint? = null
        for (point in points) {
            if (point.isInside(zones)) {
                last = null
                continue
            }
            val before = last
            if (before == null || point.distanceM == before.distanceM &&
                (point.atMillis - before.atMillis) - (point.movingMillis - before.movingMillis) > LEAST_PAUSE_MILLIS
            ) {
                segments += mutableListOf<TrackPoint>()
            }
            segments.last() += point
            last = point
        }
        return segments
    }

    /** Reads the tracks of one file as one activity. Throws when it holds no timed track. */
    fun read(input: InputStream): Pair<Activity, List<TrackPoint>> = read(Xml.newPullParser().apply { setInput(input, null) })

    /** For a test, which has no Android parser. */
    internal fun read(parser: XmlPullParser): Pair<Activity, List<TrackPoint>> {
        val stamps = mutableListOf<Stamp>()
        var part = 0
        var name: String? = null
        var fileName: String? = null
        var type: String? = null
        // The elements around the current one, the outermost first.
        val path = mutableListOf<String>()
        var latitude = 0.0
        var longitude = 0.0
        var altitude: Float? = null
        var isInPoint = false
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.END_TAG) {
                if (parser.name == "trkpt") isInPoint = false
                path.removeLastOrNull()
            }
            if (parser.eventType != XmlPullParser.START_TAG) continue
            val tag = parser.name
            // Waypoints, routes and extensions use the same names, so a value counts only where it is expected.
            val parent = path.lastOrNull()
            path += tag
            // Reading the text of an element also passes its end.
            fun text() = parser.nextText().trim().also { path.removeAt(path.lastIndex) }
            when (tag) {
                "trkseg" -> part++
                "trkpt" -> {
                    latitude = parser.getAttributeValue(null, "lat").toDouble()
                    longitude = parser.getAttributeValue(null, "lon").toDouble()
                    require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Bad position" }
                    altitude = null
                    isInPoint = true
                }
                "ele" -> if (isInPoint && parent == "trkpt") altitude = text().toFloatOrNull()
                "time" -> if (isInPoint && parent == "trkpt") {
                    val at = millisOf(text())
                    require(stamps.size < MAX_POINTS) { "File too large" }
                    stamps += Stamp(at, latitude, longitude, altitude, part)
                }
                "name" -> when {
                    parent == "trk" && name == null -> name = text()
                    parent == "metadata" -> fileName = text()
                }
                "type" -> if (parent == "trk" && type == null) type = text().lowercase()
            }
        }
        val points = track(stamps)
        require(points.size > 1) { "No timed track" }
        val last = points.last()
        val isWalk = type?.let { "walk" in it || "hik" in it }
            ?: (last.distanceM / (last.movingMillis / 1_000.0).coerceAtLeast(1.0) < WALK_BELOW_MPS)
        val kind = if (isWalk) ActivityType.WALK else ActivityType.RUN
        val altitudes = points.mapNotNull { it.altitudeM?.toDouble() }
        val climbSource = climbSourceOfFile(points)
        val activity = Activity(
            id = points[0].atMillis,
            type = kind,
            title = (name?.takeIf { it.isNotEmpty() } ?: fileName?.takeIf { it.isNotEmpty() })?.takeWhole(Activity.MOST_TITLE)
                ?: ActivityRepository.defaultTitle(kind, points[0].atMillis),
            endedAtMillis = last.atMillis,
            zoneId = ZoneId.systemDefault().id,
            distanceM = last.distanceM,
            movingMillis = last.movingMillis,
            climbM = Analysis.climb(altitudes, climbSource).takeIf { altitudes.isNotEmpty() },
            climbSource = climbSource,
            hasRoute = true,
        )
        return activity to points
    }

    /** GPX times are UTC, and some writers leave out the mark that says so. */
    private fun millisOf(time: String): Long = try {
        OffsetDateTime.parse(time).toInstant()
    } catch (_: DateTimeParseException) {
        LocalDateTime.parse(time).toInstant(ZoneOffset.UTC)
    }.toEpochMilli()

    /** A file with heights for only a few of its points draws no usable profile, so terrain data may replace those. */
    internal fun climbSourceOfFile(points: List<TrackPoint>): ClimbSource {
        val measured = points.count { it.altitudeM != null }
        return when {
            measured == 0 -> ClimbSource.NONE
            measured * 2 < points.size -> ClimbSource.GPS
            else -> ClimbSource.FILE
        }
    }

    /** One timed position in a file. [part] counts the track segments, which a recorder starts anew after a pause. */
    internal class Stamp(val atMillis: Long, val latitude: Double, val longitude: Double, val altitudeM: Float?, val part: Int)

    /** Adds up distance and moving time. What happened during a gap was not recorded, like a bus ride, so it adds neither. */
    internal fun track(stamps: List<Stamp>): List<TrackPoint> {
        val steps = stamps.zipWithNext { a, b -> b.atMillis - a.atMillis }.filter { it > 0 }.sorted()
        // Some files hold a point only every few minutes, so what counts as a gap depends on the usual step.
        val gapMillis = maxOf(LEAST_GAP_MILLIS, steps.getOrElse(steps.size / 2) { 0 } * GAP_STEPS)
        val points = mutableListOf<TrackPoint>()
        var part = 0
        for (stamp in stamps) {
            val last = points.lastOrNull()
            val dt = if (last == null) 0L else stamp.atMillis - last.atMillis
            if (last != null && dt <= 0) continue
            val isGap = last == null || stamp.part != part || dt > gapMillis
            val step = if (isGap) 0.0 else Geo.distance(last.latitude, last.longitude, stamp.latitude, stamp.longitude)
            val speed = if (isGap) 0.0 else step / (dt / 1_000.0)
            points += TrackPoint(
                stamp.atMillis, stamp.latitude, stamp.longitude, stamp.altitudeM, (last?.distanceM ?: 0.0) + step,
                (last?.movingMillis ?: 0L) + if (speed < STILL_MPS) 0L else dt, speed.toFloat(),
            )
            part = stamp.part
        }
        return points
    }

    /** Most control characters may not appear in XML at all, not even escaped, so they are left out. */
    private fun escape(text: String) = buildString {
        text.codePoints().forEach {
            if (it == '\t'.code || it == '\n'.code || it == '\r'.code || it in 0x20..0xD7FF || it in 0xE000..0xFFFD || it >= 0x10000) {
                appendCodePoint(it)
            }
        }
    }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
