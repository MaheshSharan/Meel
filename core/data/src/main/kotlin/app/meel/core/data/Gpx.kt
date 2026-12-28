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
    private val OTHER_SPORTS = listOf(
        "cycl", "bik", "ride", "swim", "rowing", "ski", "snowboard", "skat", "kayak", "canoe", "paddl", "surf", "sail", "golf", "driving", "motor",
    )
    private const val WALK_BELOW_MPS = 1.9
    private const val STILL_MPS = 0.5
    internal const val MAX_POINTS = 200_000
    private const val LEAST_GAP_MILLIS = 60_000L
    private const val GAP_STEPS = 10
    private const val LEAST_PAUSE_MILLIS = 5_000L

    // Ground covered without a position still counts when it was lost this briefly and at a pace a person can keep.
    private const val MOST_UNSEEN_MILLIS = 5 * 60_000L
    private const val MOST_UNSEEN_MPS = 6.0

    // Faster than this from one end of these seconds to the other is a vehicle, and so are its steps above half of it.
    private const val VEHICLE_MPS = 8.0
    private const val VEHICLE_WINDOW_MILLIS = 15_000L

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
    fun read(input: InputStream): FileActivity = read(Xml.newPullParser().apply { setInput(input, null) })

    /** For a test, which has no Android parser. */
    internal fun read(parser: XmlPullParser): FileActivity {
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
        return activity(stamps, name?.takeIf { it.isNotEmpty() } ?: fileName?.takeIf { it.isNotEmpty() }, type?.let(::sportOf))
    }

    /** A type is free text, or a number in some exports, so only words that clearly name another sport refuse a file. */
    private fun sportOf(type: String) = when {
        "walk" in type || "hik" in type -> Sport.WALK
        "run" in type || "jog" in type -> Sport.RUN
        OTHER_SPORTS.any { it in type } -> Sport.FOREIGN
        else -> Sport.RUN
    }

    /**
     * What the timed positions of a file make, the same for every kind of file. Throws when they are no track.
     * Without a [sport] the speed decides between a run and a walk.
     */
    internal fun activity(stamps: List<Stamp>, name: String?, sport: Sport?): FileActivity {
        if (sport == Sport.FOREIGN) return FileActivity.OtherSport
        val points = track(stamps)
        require(points.size > 1) { "No timed track" }
        val last = points.last()
        val isSlow = last.distanceM / (last.movingMillis / 1_000.0).coerceAtLeast(1.0) < WALK_BELOW_MPS
        val kind = when (sport) {
            Sport.RUN -> ActivityType.RUN
            Sport.WALK -> ActivityType.WALK
            // Some formats have no word for a walk, so an unnamed sport passes only at a walking pace.
            Sport.UNNAMED -> if (isSlow) ActivityType.WALK else return FileActivity.OtherSport
            Sport.FOREIGN -> return FileActivity.OtherSport
            null -> if (isSlow) ActivityType.WALK else ActivityType.RUN
        }
        val altitudes = points.mapNotNull { it.altitudeM?.toDouble() }
        val climbSource = climbSourceOfFile(points)
        val activity = Activity(
            id = points[0].atMillis,
            type = kind,
            title = name?.takeWhole(Activity.MOST_TITLE) ?: ActivityRepository.defaultTitle(kind, points[0].atMillis),
            endedAtMillis = last.atMillis,
            zoneId = ZoneId.systemDefault().id,
            distanceM = last.distanceM,
            movingMillis = last.movingMillis,
            climbM = Analysis.climb(altitudes, climbSource).takeIf { altitudes.isNotEmpty() },
            climbSource = climbSource,
            hasRoute = true,
        )
        return FileActivity.Found(activity, points)
    }

    /** GPX times are UTC, and some writers leave out the mark that says so. */
    internal fun millisOf(time: String): Long = try {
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

    /**
     * Adds up distance and moving time. A new segment joins nothing. Over a gap only what a person could have covered in
     * a short loss of signal counts, and what went by at the speed of a vehicle counts nowhere.
     */
    internal fun track(stamps: List<Stamp>): List<TrackPoint> {
        val inOrder = mutableListOf<Stamp>()
        stamps.forEach { if (inOrder.isEmpty() || it.atMillis > inOrder.last().atMillis) inOrder += it }
        val steps = inOrder.zipWithNext { a, b -> b.atMillis - a.atMillis }.sorted()
        // Some files hold a point only every few minutes, so what counts as a gap depends on the usual step.
        val gapMillis = maxOf(LEAST_GAP_MILLIS, steps.getOrElse(steps.size / 2) { 0 } * GAP_STEPS)
        val rides = rides(inOrder, gapMillis)
        val points = mutableListOf<TrackPoint>()
        inOrder.forEachIndexed { i, stamp ->
            val before = inOrder.getOrNull(i - 1)
            val last = points.lastOrNull()
            var step = 0.0
            var millis = 0L
            if (before != null && before.part == stamp.part && !rides[i]) {
                val dt = stamp.atMillis - before.atMillis
                val meters = metersBetween(before, stamp)
                val mps = meters / (dt / 1_000.0)
                val isSeen = dt <= gapMillis
                if (isSeen || dt <= MOST_UNSEEN_MILLIS && mps in STILL_MPS..MOST_UNSEEN_MPS) {
                    step = meters
                    if (mps >= STILL_MPS) millis = dt
                }
            }
            points += TrackPoint(
                stamp.atMillis, stamp.latitude, stamp.longitude, stamp.altitudeM, (last?.distanceM ?: 0.0) + step,
                (last?.movingMillis ?: 0L) + millis, if (millis == 0L) 0f else (step / (millis / 1_000.0)).toFloat(),
            )
        }
        return points
    }

    /**
     * Which steps, told by the point that ends them, were ridden. Speed is taken over some seconds, because a single
     * step of a runner can look as fast as a car when a position is off by a few metres.
     */
    private fun rides(stamps: List<Stamp>, gapMillis: Long): BooleanArray {
        val rides = BooleanArray(stamps.size)
        var start = 0
        for (i in 1 until stamps.size) {
            val dt = stamps[i].atMillis - stamps[i - 1].atMillis
            if (stamps[i].part != stamps[i - 1].part || dt > gapMillis) {
                start = i
                continue
            }
            while (start < i - 1 && stamps[start + 1].atMillis <= stamps[i].atMillis - VEHICLE_WINDOW_MILLIS) start++
            val millis = maxOf(stamps[i].atMillis - stamps[start].atMillis, VEHICLE_WINDOW_MILLIS)
            if (metersBetween(stamps[start], stamps[i]) <= VEHICLE_MPS * millis / 1_000) continue
            for (k in start + 1..i) {
                val seconds = (stamps[k].atMillis - stamps[k - 1].atMillis) / 1_000.0
                if (metersBetween(stamps[k - 1], stamps[k]) > VEHICLE_MPS / 2 * seconds) rides[k] = true
            }
        }
        return rides
    }

    private fun metersBetween(a: Stamp, b: Stamp) = Geo.distance(a.latitude, a.longitude, b.latitude, b.longitude)

    /** Most control characters may not appear in XML at all, not even escaped, so they are left out. */
    private fun escape(text: String) = buildString {
        text.codePoints().forEach {
            if (it == '\t'.code || it == '\n'.code || it == '\r'.code || it in 0x20..0xD7FF || it in 0xE000..0xFFFD || it >= 0x10000) {
                appendCodePoint(it)
            }
        }
    }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
