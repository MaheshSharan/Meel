package app.meel.core.data

import android.util.Xml
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Analysis
import app.meel.core.tracking.Geo
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/** Points that are outside every privacy zone. */
fun List<TrackPoint>.outside(zones: List<PrivacyZone>): List<TrackPoint> =
    filter { point -> zones.none { Geo.distance(point.latitude, point.longitude, it.latitude, it.longitude) <= it.radiusM } }

object Gpx {
    private const val WALK_BELOW_MPS = 1.9
    private const val STILL_MPS = 0.5
    private const val MAX_POINTS = 200_000

    fun write(activity: Activity, points: List<TrackPoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Meel\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("<trk><name>${escape(activity.title)}</name>")
        append("<type>${if (activity.type == ActivityType.RUN) "running" else "walking"}</type><trkseg>\n")
        points.forEach {
            append("<trkpt lat=\"${it.latitude}\" lon=\"${it.longitude}\">")
            it.altitudeM?.let { altitude -> append("<ele>$altitude</ele>") }
            append("<time>${Instant.ofEpochMilli(it.atMillis)}</time></trkpt>\n")
        }
        append("</trkseg></trk></gpx>\n")
    }

    /** Reads the tracks of one file as one activity. Throws when it holds no timed track. */
    fun read(input: InputStream): Pair<Activity, List<TrackPoint>> {
        val parser = Xml.newPullParser().apply { setInput(input, null) }
        val points = mutableListOf<TrackPoint>()
        var name: String? = null
        var type: String? = null
        var latitude = 0.0
        var longitude = 0.0
        var altitude: Float? = null
        var isInPoint = false
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.END_TAG && parser.name == "trkpt") isInPoint = false
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "trkpt" -> {
                    latitude = parser.getAttributeValue(null, "lat").toDouble()
                    longitude = parser.getAttributeValue(null, "lon").toDouble()
                    require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Bad position" }
                    altitude = null
                    isInPoint = true
                }
                "ele" -> if (isInPoint) altitude = parser.nextText().trim().toFloatOrNull()
                "time" -> if (isInPoint) {
                    val at = OffsetDateTime.parse(parser.nextText().trim()).toInstant().toEpochMilli()
                    require(points.size < MAX_POINTS) { "File too large" }
                    points.next(at, latitude, longitude, altitude)?.let { points += it }
                }
                "name" -> if (name == null) name = parser.nextText().trim().take(80)
                "type" -> if (type == null) type = parser.nextText().trim().lowercase()
            }
        }
        require(points.size > 1) { "No timed track" }
        val last = points.last()
        val isWalk = type?.let { "walk" in it || "hik" in it }
            ?: (last.distanceM / (last.movingMillis / 1_000.0).coerceAtLeast(1.0) < WALK_BELOW_MPS)
        val kind = if (isWalk) ActivityType.WALK else ActivityType.RUN
        val altitudes = points.mapNotNull { it.altitudeM?.toDouble() }
        val activity = Activity(
            id = points[0].atMillis,
            type = kind,
            title = name?.takeIf { it.isNotEmpty() } ?: ActivityRepository.defaultTitle(kind, points[0].atMillis),
            endedAtMillis = last.atMillis,
            zoneId = ZoneId.systemDefault().id,
            distanceM = last.distanceM,
            movingMillis = last.movingMillis,
            climbM = Analysis.climb(altitudes).takeIf { altitudes.isNotEmpty() },
            climbSource = if (altitudes.isEmpty()) ClimbSource.NONE else ClimbSource.GPS,
            hasRoute = true,
        )
        return activity to points
    }

    private fun List<TrackPoint>.next(at: Long, latitude: Double, longitude: Double, altitude: Float?): TrackPoint? {
        val last = lastOrNull() ?: return TrackPoint(at, latitude, longitude, altitude, 0.0, 0, 0f)
        val dt = at - last.atMillis
        if (dt <= 0) return null
        val step = Geo.distance(last.latitude, last.longitude, latitude, longitude)
        val speed = step / (dt / 1_000.0)
        val moving = if (speed < STILL_MPS) 0 else dt
        return TrackPoint(at, latitude, longitude, altitude, last.distanceM + step, last.movingMillis + moving, speed.toFloat())
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
