package app.meel.core.data

import app.meel.core.model.ActivityType
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser
import java.time.Instant

class TcxTest {
    private fun point(second: Int, meters: Double) =
        "<Trackpoint><Time>${Instant.ofEpochSecond(1_700_000_000L + second)}</Time><Position>" +
            "<LatitudeDegrees>${12.9 + meters / Geo.METERS_PER_DEGREE}</LatitudeDegrees><LongitudeDegrees>77.6</LongitudeDegrees></Position>" +
            "<AltitudeMeters>900.0</AltitudeMeters><HeartRateBpm><Value>120</Value></HeartRateBpm></Trackpoint>"

    /** A minute at [mps], in two laps. */
    private fun activity(sport: String, mps: Double) =
        "<Activity Sport=\"$sport\"><Id>2023-11-14T22:13:20Z</Id>" +
            "<Lap><Track>${(0..30).joinToString("") { point(it, it * mps) }}</Track></Lap>" +
            "<Lap><Track>${(31..60).joinToString("") { point(it, it * mps) }}</Track></Lap></Activity>"

    private fun read(vararg activities: String) = Tcx.read(
        KXmlParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(
                ("<?xml version=\"1.0\"?><TrainingCenterDatabase xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\">" +
                    "<Activities>${activities.joinToString("")}</Activities></TrainingCenterDatabase>").reader(),
            )
        },
    )

    @Test
    fun `reads a run with its laps joined`() {
        val found = read(activity("Running", 3.0)).single() as FileActivity.Found
        assertEquals(ActivityType.RUN, found.activity.type)
        assertEquals(180.0, found.activity.distanceM, 1.0)
        assertEquals(60_000L, found.activity.movingMillis)
        assertEquals(1_700_000_000_000L, found.activity.id)
    }

    @Test
    fun `refuses cycling and takes other only at a walking pace`() {
        assertEquals(FileActivity.OtherSport, read(activity("Biking", 6.0)).single())
        assertEquals(FileActivity.OtherSport, read(activity("Other", 3.0)).single())
        assertEquals(ActivityType.WALK, (read(activity("Other", 1.3)).single() as FileActivity.Found).activity.type)
    }

    @Test
    fun `keeps activities of one file apart`() {
        val found = read(activity("Running", 3.0), activity("Biking", 6.0))
        assertTrue(found[0] is FileActivity.Found)
        assertEquals(FileActivity.OtherSport, found[1])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a file without positions is no activity`() {
        read("<Activity Sport=\"Running\"><Lap><Track></Track></Lap></Activity>")
    }
}
