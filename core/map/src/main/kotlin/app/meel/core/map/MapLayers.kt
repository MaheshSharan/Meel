package app.meel.core.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import app.meel.core.model.Position
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOffset
import org.maplibre.android.style.layers.PropertyFactory.iconPadding
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val HEAT = "meel-heat"
private const val ROUTE = "meel-route"
private const val TRACK = "meel-track"

/** The older part of a long track, which is sent to the map only when it grows by another [PART] points. */
private const val DONE = "meel-track-done"
private const val PART = 500
private const val ENDS = "meel-ends"
private const val MARKS = "meel-marks"
private const val HERE = "meel-here"
private const val COLOR = "color"
private const val ICON = "icon"
private const val RANK = "rank"
private const val HEAT_COLOR = "#FF6B1A"

/** How much wider than the track its edge is, and how much narrower a route to follow. */
private const val EDGE = 4f
private const val ROUTE_FILL = -1f

/** From slow to fast. Told apart by brightness too, not only by hue. */
internal val PaceColors = listOf(0xFFD9423A, 0xFFF08A3C, 0xFFF5CF58, 0xFF56C7B0, 0xFF2F8CFF).map { it.toInt() }

/** Colours for drawing over the current map. */
internal class Ink(val line: Int, val edge: Int, val accent: Int, val pill: Int, val onPill: Int, val scale: Float)

/** Meel's own layers over any base map. */
internal class MapLayers(private val style: Style, private val ink: Ink) {
    init {
        listOf(HEAT, ROUTE, DONE, TRACK, ENDS, HERE, MARKS).forEach { style.addSource(GeoJsonSource(it)) }
        // The base map's names come after all its ground and roads. Lines go under them, so streets stay readable.
        // The night style has boundary lines between its road names and place names, so look for road names first.
        val names = (style.layers.firstOrNull { it is SymbolLayer && it.id.startsWith("highway_name") }
            ?: style.layers.takeLastWhile { it is SymbolLayer }.firstOrNull())?.id
        listOf(
            line(HEAT, HEAT, lineWidth(4f)).withProperties(lineColor(HEAT_COLOR), lineOpacity(0.38f)),
            line("$ROUTE-edge", ROUTE, width(EDGE)).withProperties(lineColor(ink.edge), lineOpacity(0.55f)),
            line(ROUTE, ROUTE, width(ROUTE_FILL)).withProperties(lineColor(ink.accent), lineDasharray(arrayOf(1.2f, 1.6f))),
            line("$DONE-edge", DONE, width(EDGE)).withProperties(lineColor(ink.edge)),
            line("$TRACK-edge", TRACK, width(EDGE)).withProperties(lineColor(ink.edge)),
            line(DONE, DONE, width(0f)).withProperties(lineColor(toColor(get(COLOR)))),
            line(TRACK, TRACK, width(0f)).withProperties(lineColor(toColor(get(COLOR)))),
        ).forEach { if (names != null) style.addLayerBelow(it, names) else style.addLayer(it) }
        style.addLayer(dot(ENDS, toColor(get(COLOR)), 5f, 3f))
        style.addLayer(CircleLayer("$HERE-halo", HERE).withProperties(circleColor(ink.accent), circleOpacity(0.22f), circleRadius(24f)))
        style.addLayer(dot(HERE, null, 8f, 3f))
        style.addLayer(
            SymbolLayer(MARKS, MARKS).withProperties(
                iconImage(get(ICON)), iconAnchor(Property.ICON_ANCHOR_BOTTOM), iconOffset(arrayOf(0f, -8f)), iconPadding(4f), symbolSortKey(get(RANK)),
            ),
        )
    }

    /** What is on the map now, so only what changed is prepared and sent again. */
    private var drawn: MapContent? = null

    /**
     * Prepares the shapes away from the main thread and then puts them on the map.
     * [isCurrent] tells whether this map style is still the one on screen.
     */
    suspend fun draw(content: MapContent, isCurrent: () -> Boolean) {
        val before = drawn
        val changes = withContext(Dispatchers.Default) { changes(before, content) }
        if (!isCurrent()) return
        content.marks.forEach { if (style.getImage(iconOf(it)) == null) style.addImage(iconOf(it), pill(it)) }
        changes.forEach { (source, features) -> set(source, features) }
        drawn = content
    }

    /** The features of every source that differs between [before] and [content]. */
    private fun changes(before: MapContent?, content: MapContent): Map<String, List<Feature>> = buildMap {
        if (content.heat != before?.heat) put(HEAT, content.heat.filter { it.size > 1 }.map { feature(it, null) })
        if (content.route != before?.route) put(ROUTE, listOfNotNull(content.route.takeIf { it.size > 1 }?.let { feature(it, null) }))
        val done = donePoints(content)
        if (before == null || done != donePoints(before) || content.track.firstOrNull() != before.track.firstOrNull()) {
            put(DONE, if (done == 0) emptyList() else listOf(feature(content.track.subList(0, done + 1), ink.line)))
        }
        val tail = content.track.drop(done)
        put(TRACK, trackParts(tail, content.paces).map { (part, pace) -> feature(part, if (pace == null) ink.line else PaceColors[pace]) })
        put(ENDS, ends(content))
        put(
            MARKS,
            content.marks.map { mark ->
                Feature.fromGeometry(mark.position.toPoint()).apply {
                    addStringProperty(ICON, iconOf(mark))
                    addNumberProperty(RANK, if (mark.isStrong) 0 else 1)
                }
            },
        )
    }

    /** A track coloured by pace does not grow, so it stays in one piece. */
    private fun donePoints(content: MapContent) = if (content.paces.isEmpty()) sealedPoints(content.track.size) else 0

    fun place(here: Position?) = set(HERE, listOfNotNull(here?.let { Feature.fromGeometry(it.toPoint()) }))

    private fun ends(content: MapContent): List<Feature> {
        val track = content.track
        if (track.isEmpty()) return emptyList()
        val shown = if (content.isFinished) listOf(track.first() to ink.edge, track.last() to ink.accent) else listOf(track.first() to ink.edge)
        return shown.map { (spot, color) -> Feature.fromGeometry(spot.toPoint()).apply { addStringProperty(COLOR, hex(color)) } }
    }

    private fun set(source: String, features: List<Feature>) {
        style.getSourceAs<GeoJsonSource>(source)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    private fun feature(line: List<Position>, color: Int?) = Feature.fromGeometry(LineString.fromLngLats(line.map { it.toPoint() })).apply {
        if (color != null) addStringProperty(COLOR, hex(color))
    }

    private fun line(id: String, source: String, width: PropertyValue<*>) = LineLayer(id, source).withProperties(
        width, lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
    )

    /** Thin over a whole town, thick at street level. [extra] pixels are added at every zoom. */
    private fun width(extra: Float) = lineWidth(
        interpolate(linear(), zoom(), stop(10, 3f + extra), stop(15, 5f + extra), stop(18, 9f + extra)),
    )

    private fun dot(source: String, fill: org.maplibre.android.style.expressions.Expression?, radius: Float, edge: Float) =
        CircleLayer(source, source).withProperties(
            if (fill != null) circleColor(fill) else circleColor(ink.accent), circleRadius(radius),
            circleStrokeColor(if (fill != null) ink.line else Color.WHITE), circleStrokeWidth(edge),
        )

    private fun iconOf(mark: MapMark) = "meel-${mark.isStrong}-${mark.text}"

    /** Drawn here instead of as map text, so labels also show without a signal for the map's fonts. */
    private fun pill(mark: MapMark): Bitmap {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (mark.isStrong) ink.pill else ink.onPill
            textSize = 12.5f * ink.scale
            typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        }
        val side = 8f * ink.scale
        val height = 22f * ink.scale
        val width = text.measureText(mark.text) + side * 2
        val bitmap = Bitmap.createBitmap(width.toInt() + 2, height.toInt() + 2, Bitmap.Config.ARGB_8888)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (mark.isStrong) ink.onPill else ink.pill }
        val radius = 7f * ink.scale
        Canvas(bitmap).apply {
            drawRoundRect(1f, 1f, width, height, radius, radius, fill)
            drawText(mark.text, side, height / 2 - (text.ascent() + text.descent()) / 2, text)
        }
        return bitmap
    }
}

private fun Position.toPoint() = Point.fromLngLat(longitude, latitude)

private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

/** Where the older part of a track of [size] points ends. Both parts share that point, so the line has no gap. */
internal fun sealedPoints(size: Int, part: Int = PART) = if (size <= part) 0 else (size - 1) / part * part

/** Cuts a track where its pace step changes. Neighbours share a point, so the line has no gaps. */
internal fun trackParts(track: List<Position>, paces: List<Int>): List<Pair<List<Position>, Int?>> {
    if (track.size < 2) return emptyList()
    if (paces.size != track.size) return listOf(track to null)
    val parts = mutableListOf<Pair<List<Position>, Int?>>()
    var from = 0
    for (i in 1..track.lastIndex) {
        // The colour of a stretch is that of the point it leads to.
        if (i == track.lastIndex || paces[i + 1] != paces[i]) {
            parts += track.subList(from, i + 1) to paces[i]
            from = i
        }
    }
    return parts
}
