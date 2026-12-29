package app.meel.feature.activities

import androidx.annotation.StringRes
import app.meel.core.data.outside
import app.meel.core.model.PrivacyZone
import app.meel.core.model.TrackPoint

/** A gap longer than this is a pause. */
private const val PAUSE_MILLIS = 60_000L

/** What the person is told about the places the picture gives away. */
internal enum class RoutePrivacy(@StringRes val note: Int?, val isWarning: Boolean = false) {
    NO_ROUTE(null),
    ALL_HIDDEN(R.string.share_privacy_all_hidden),
    CUT(R.string.share_privacy_cut),
    END_SHOWN(R.string.share_privacy_end_shown, isWarning = true),
    UNCOVERED(R.string.share_privacy_uncovered, isWarning = true),
}

/** The route as the picture draws it: in pieces, so that no line crosses a zone or a pause. */
internal class SharedRoute(val pieces: List<List<TrackPoint>>, val privacy: RoutePrivacy) {
    val isDrawn get() = pieces.sumOf { it.size } > 1
}

internal fun sharedRoute(points: List<TrackPoint>, zones: List<PrivacyZone>): SharedRoute {
    val pieces = mutableListOf<MutableList<TrackPoint>>()
    var last: TrackPoint? = null
    var cut = 0
    for (point in points) {
        if (listOf(point).outside(zones).isEmpty()) {
            cut++
            last = null
            continue
        }
        if (last == null || point.atMillis - last.atMillis > PAUSE_MILLIS) pieces.add(mutableListOf())
        pieces.last().add(point)
        last = point
    }
    val privacy = when {
        points.size < 2 -> RoutePrivacy.NO_ROUTE
        points.size - cut < 2 -> RoutePrivacy.ALL_HIDDEN
        cut == 0 -> RoutePrivacy.UNCOVERED
        listOf(points.first(), points.last()).outside(zones).isNotEmpty() -> RoutePrivacy.END_SHOWN
        else -> RoutePrivacy.CUT
    }
    return SharedRoute(pieces, privacy)
}
