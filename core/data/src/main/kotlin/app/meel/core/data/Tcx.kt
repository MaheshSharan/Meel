package app.meel.core.data

import org.xmlpull.v1.XmlPullParser

/** Garmin's Training Center XML. */
internal object Tcx {
    /** Each activity of the file apart. Courses and workouts hold no activity, so they are not read. */
    fun read(parser: XmlPullParser): List<FileActivity> {
        val found = mutableListOf<FileActivity>()
        val path = mutableListOf<String>()
        var stamps = mutableListOf<Gpx.Stamp>()
        var count = 0
        var sport: Sport? = null
        var part = 0
        var tracksInLap = 0
        var time: Long? = null
        var latitude: Double? = null
        var longitude: Double? = null
        var altitude: Float? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.END_TAG) {
                path.removeLastOrNull()
                if (parser.name == "Trackpoint") {
                    val at = time
                    val north = latitude
                    val east = longitude
                    // A point without a position, as indoors, says nothing about the way.
                    if (at != null && north != null && east != null) {
                        require(north in -90.0..90.0 && east in -180.0..180.0) { "Bad position" }
                        require(count++ < Gpx.MAX_POINTS) { "File too large" }
                        stamps += Gpx.Stamp(at, north, east, altitude, part)
                    }
                }
                // Without a single position there is nothing to keep, but another sport is still worth saying.
                if (parser.name == "Activity" && (sport == Sport.FOREIGN || stamps.size > 1)) found += Gpx.activity(stamps, null, sport)
            }
            if (parser.eventType != XmlPullParser.START_TAG) continue
            val tag = parser.name
            val parent = path.lastOrNull()
            path += tag
            fun text() = parser.nextText().trim().also { path.removeAt(path.lastIndex) }
            when (tag) {
                "Activity" -> {
                    stamps = mutableListOf()
                    part = 0
                    sport = parser.getAttributeValue(null, "Sport")?.let(::sportOf)
                }
                "Lap" -> tracksInLap = 0
                // A second track within one lap is what follows a pause. A new lap alone is not.
                "Track" -> if (tracksInLap++ > 0) part++
                "Trackpoint" -> {
                    time = null
                    latitude = null
                    longitude = null
                    altitude = null
                }
                "Time" -> if (parent == "Trackpoint") time = Gpx.millisOf(text())
                "LatitudeDegrees" -> if (parent == "Position") latitude = text().toDouble()
                "LongitudeDegrees" -> if (parent == "Position") longitude = text().toDouble()
                "AltitudeMeters" -> if (parent == "Trackpoint") altitude = text().toFloatOrNull()
            }
        }
        require(found.isNotEmpty()) { "No timed track" }
        return found
    }

    /** The format itself knows only Running, Biking and Other. Some writers add their own words. */
    private fun sportOf(name: String) = when (name.lowercase()) {
        "running" -> Sport.RUN
        "walking", "hiking" -> Sport.WALK
        "other" -> Sport.UNNAMED
        else -> Sport.FOREIGN
    }
}
