package app.meel.core.data

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

class GpxFileTest {
    private val activity = Activity(
        id = 0, type = ActivityType.WALK, title = "Tom & Jerry <3", endedAtMillis = 0, zoneId = "UTC", distanceM = 0.0, movingMillis = 0,
    )

    /** North at 1.5 m/s, one point a second. After second 60 comes a pause of ten minutes, during which they move on. */
    private val points = (0..120).map { s ->
        val pause = if (s > 60) 600 else 0
        val meters = s * 1.5 + if (s > 60) 500.0 else 0.0
        TrackPoint(
            (s + pause) * 1_000L, 12.9 + meters / Geo.METERS_PER_DEGREE, 77.6, 900f + s % 5,
            distanceM = (if (s > 60) s - 1 else s) * 1.5, movingMillis = s * 1_000L, speedMps = 1.5f,
        )
    }

    private fun parse(text: String) = Gpx.read(
        KXmlParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(text.reader())
        },
    )

    private fun read(text: String) = (parse(text) as FileActivity.Found).let { it.activity to it.points }

    @Test
    fun `another sport named in the file is refused`() {
        val text = Gpx.write(activity, points)
        for (type in listOf("cycling", "Ride", "swimming", "e_bike_ride")) {
            assertEquals(FileActivity.OtherSport, parse(text.replace("<type>walking</type>", "<type>$type</type>")))
        }
        for (type in listOf("trail_running", "9")) {
            assertEquals(ActivityType.RUN, read(text.replace("<type>walking</type>", "<type>$type</type>")).first.type)
        }
    }

    private fun segments(text: String) = text.split("<trkseg>").size - 1

    @Test
    fun `what was written is read back, and a pause stays a break`() {
        val text = Gpx.write(activity, points)
        val (read, track) = read(text)

        assertEquals(2, segments(text))
        assertEquals(activity.title, read.title)
        assertEquals(ActivityType.WALK, read.type)
        assertEquals(points.map { it.atMillis }, track.map { it.atMillis })
        assertEquals(points.map { it.latitude }, track.map { it.latitude })
        assertEquals(points.map { it.altitudeM }, track.map { it.altitudeM })
        // Neither the 500 m nor the ten minutes of the pause come back.
        assertEquals(points.last().distanceM, read.distanceM, 1.0)
        // A file cannot say how much of a break was moving, so the second after resuming goes too.
        assertEquals(points.last().movingMillis - 1_000, read.movingMillis)
    }

    @Test
    fun `a privacy zone leaves a break, not a straight line across it`() {
        val middle = points[30]
        val text = Gpx.write(activity, points, listOf(PrivacyZone(id = 1, name = "Home", latitude = middle.latitude, longitude = middle.longitude, radiusM = 16)))
        val (read, track) = read(text)

        assertEquals(3, segments(text))
        assertEquals(points.size - 21, track.size)
        // The 22 steps that touch the hidden points are gone from the distance too.
        assertEquals(points.last().distanceM - 22 * 1.5, read.distanceM, 1.0)
    }

    @Test
    fun `the name and type are those of the track, and a time may leave out that it is UTC`() {
        val (read, track) = read(
            """<gpx xmlns="http://www.topografix.com/GPX/1/1"><metadata><name>File</name></metadata>
            <wpt lat="12.9" lon="77.6"><name>Cafe</name><type>walking</type><time>2020-01-01T00:00:00Z</time></wpt>
            <trk><name>Morning</name><type>running</type><trkseg>
            <trkpt lat="12.9" lon="77.6"><name>Start</name><time>2026-03-01T06:00:00Z</time></trkpt>
            <trkpt lat="12.9001" lon="77.6"><time>2026-03-01T06:00:05</time><extensions><time>nonsense</time></extensions></trkpt>
            </trkseg></trk></gpx>""",
        )
        assertEquals("Morning", read.title)
        assertEquals(ActivityType.RUN, read.type)
        assertEquals(5_000, track.last().atMillis - track.first().atMillis)
    }

    @Test
    fun `control characters in a title leave a file that can still be read`() {
        val title = "A\u0000B\u000BC\u001F \uD83C\uDFC3 & \uD800"
        val (read, _) = read(Gpx.write(activity.copy(title = title), points))
        assertEquals("ABC \uD83C\uDFC3 &", read.title)
    }

    @Test
    fun `standing still in an automatic pause does not break the track`() {
        val standing = (0..30).map { s -> TrackPoint(s * 1_000L, 12.9, 77.6, null, 0.0, 0, 0f) }
        assertEquals(1, segments(Gpx.write(activity, standing)))
    }
}
