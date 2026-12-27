package app.meel.core.data

import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.BestEffort
import app.meel.core.model.ClimbSource
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Analysis
import app.meel.core.tracking.HeartRate
import app.meel.core.tracking.RouteMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class ActivityRepository @Inject internal constructor(private val dao: ActivityDao, private val journal: JournalDao) {
    val activities: Flow<List<Activity>> = dao.all().map { rows -> rows.map { it.activity } }

    /** Fastest run for each standard distance. */
    val bests: Flow<List<BestEffort>> = dao.bests()

    fun activity(id: Long): Flow<Activity?> = dao.observe(id).map { it?.activity }

    suspend fun laps(id: Long): List<Lap> = journal.laps(id).map { it.lap }

    /** Saves an activity from a file. One that is already here gets the measurements but keeps what the person wrote. True when it is new. */
    suspend fun add(activity: Activity, points: List<TrackPoint>): Boolean {
        val old = dao.observe(activity.id).first()?.activity
        val merged = if (old == null) activity else {
            activity.copy(
                type = old.type, title = old.title, note = old.note, effort = old.effort, zoneId = old.zoneId, steps = old.steps,
                averageHeart = old.averageHeart, maxHeart = old.maxHeart,
            ).keepingEntered(old)
        }
        save(merged, points)
        return old == null
    }

    /** Raw heart rate readings of a recording. Backups leave them out, so they can be missing. */
    suspend fun heart(id: Long): List<HeartSample> = journal.heart(id).map { it.sample }

    /** Earlier activities along the same way as [id], newest first. Only the latest candidates are compared, since each needs its route. */
    suspend fun matches(id: Long): List<Activity> = withContext(Dispatchers.Default) {
        val all = activities.first()
        val own = all.firstOrNull { it.id == id && it.hasRoute } ?: return@withContext emptyList()
        val way = points(id)
        all.asSequence().filter { it.id < id && it.hasRoute && it.type == own.type && RouteMatch.hasSimilarLength(it.distanceM, own.distanceM) }
            .take(MOST_COMPARED).toList().filter { RouteMatch.isSameWay(way, points(it.id)) }
    }

    /** The latest recorded ways, thinned for drawing many at once. Null [type] takes all. */
    suspend fun tracks(type: ActivityType?): List<List<Position>> = withContext(Dispatchers.Default) {
        val tracks = activities.first().filter { it.hasRoute && (type == null || it.type == type) }.take(MOST_TRACKS)
            .map { points(it.id).thinned(HEAT_STEP_M) }.filter { it.size > 1 }
        // Years of running must still open quickly, so many tracks are drawn with fewer points each.
        val step = tracks.sumOf { it.size } / MOST_HEAT_POINTS + 1
        if (step == 1) tracks else tracks.map { track -> track.filterIndexed { i, _ -> i % step == 0 || i == track.lastIndex } }
    }

    suspend fun save(id: Long, laps: List<Lap>) = journal.save(laps.map { LapEntity(id, it) })

    suspend fun points(id: Long): List<TrackPoint> = withContext(Dispatchers.Default) {
        dao.stream(id)?.points?.unpackPoints().orEmpty()
    }

    /** Turns a finished recording into an activity. The raw log stays, so a better engine can redo it later. */
    suspend fun saveRecording(sessionId: Long, type: ActivityType): Long = withContext(Dispatchers.Default) {
        val old = dao.observe(sessionId).first()?.activity
        val events = journal.events(sessionId).map { it.event }
        val run = Analysis.finish(type, journal.hasAutoPause(sessionId) == true, events, journal.fixes(sessionId).map { it.fix })
        val hasRoute = run.snapshot.points.size > 1
        val heart = HeartRate.during(events, heart(sessionId))
        // Terrain heights fetched before stay, and need no network a second time.
        val terrain = if (hasRoute && old?.climbSource == ClimbSource.TERRAIN) points(sessionId) else emptyList()
        val points = if (terrain.isEmpty()) run.snapshot.points else run.snapshot.points.withHeightsOf(terrain)
        val activity = Activity(
            id = sessionId,
            type = old?.type ?: type,
            title = old?.title ?: defaultTitle(type, sessionId),
            note = old?.note.orEmpty(),
            effort = old?.effort,
            endedAtMillis = events.last().atMillis,
            zoneId = old?.zoneId ?: ZoneId.systemDefault().id,
            distanceM = run.snapshot.distanceM,
            movingMillis = run.snapshot.movingMillis,
            climbM = if (terrain.isEmpty()) run.snapshot.climbM.takeIf { hasRoute }
            else Analysis.climb(points.mapNotNull { it.altitudeM?.toDouble() }),
            climbSource = when {
                !hasRoute -> ClimbSource.NONE
                terrain.isEmpty() -> ClimbSource.GPS
                else -> ClimbSource.TERRAIN
            },
            steps = run.steps,
            hasRoute = hasRoute,
            averageHeart = HeartRate.average(heart),
            maxHeart = heart.maxOfOrNull { it.bpm },
        ).let { if (old == null) it else it.keepingEntered(old) }
        if (!hasRoute) {
            dao.deleteStream(sessionId)
            dao.deleteEfforts(sessionId)
        }
        save(activity, points)
        journal.finish(sessionId, Analysis.VERSION)
        sessionId
    }

    /** Computes recordings from an older engine again. What the person wrote or typed stays. */
    suspend fun refreshRecordings() = journal.outdated(Analysis.VERSION).forEach { session ->
        if (dao.observe(session.id).first() != null) saveRecording(session.id, session.type)
        else journal.finish(session.id, Analysis.VERSION)
    }

    suspend fun save(activity: Activity, points: List<TrackPoint> = emptyList()) = withContext(Dispatchers.Default) {
        if (points.isEmpty()) {
            dao.save(ActivityEntity(activity))
        } else {
            val efforts = Analysis.BEST_DISTANCES.mapNotNull { distance ->
                Analysis.fastest(points, distance)?.let { BestEffortEntity(BestEffort(activity.id, distance, it)) }
            }
            dao.save(ActivityEntity(activity), ActivityStreamEntity(activity.id, points.packPoints()), efforts)
        }
    }

    /** Replaces GPS heights with terrain heights, one per point. Touches nothing else, because the person may be editing meanwhile. */
    suspend fun applyTerrain(id: Long, points: List<TrackPoint>, altitudes: List<Double>): List<TrackPoint> {
        val corrected = points.zip(altitudes) { point, altitude -> point.copy(altitudeM = altitude.toFloat()) }
        dao.saveTerrain(ActivityStreamEntity(id, withContext(Dispatchers.Default) { corrected.packPoints() }), Analysis.climb(altitudes))
        return corrected
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        journal.delete(id)
        journal.deleteLaps(id)
    }

    companion object {
        private const val MOST_COMPARED = 60
        private const val MOST_TRACKS = 500
        private const val MOST_HEAT_POINTS = 60_000
        private const val HEAT_STEP_M = 12.0

        fun defaultTitle(type: ActivityType, startMillis: Long): String {
            val part = when (Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).hour) {
                in 4..11 -> "Morning"
                in 12..16 -> "Afternoon"
                in 17..20 -> "Evening"
                else -> "Night"
            }
            return "$part ${if (type == ActivityType.RUN) "run" else "walk"}"
        }
    }
}

private fun Activity.keepingEntered(old: Activity) = if (!old.hasEnteredMeasures) this else {
    copy(distanceM = old.distanceM, movingMillis = old.movingMillis, endedAtMillis = old.endedAtMillis, hasEnteredMeasures = true)
}

/** These points with the heights of [from], read off by time. Both are in time order. */
internal fun List<TrackPoint>.withHeightsOf(from: List<TrackPoint>): List<TrackPoint> {
    var next = 0
    return map { point ->
        while (next < from.size && from[next].atMillis < point.atMillis) next++
        val after = from.getOrNull(next) ?: from.last()
        val before = from.getOrNull(next - 1) ?: after
        val span = after.atMillis - before.atMillis
        val share = if (span <= 0) 1f else ((point.atMillis - before.atMillis).toFloat() / span).coerceIn(0f, 1f)
        val low = before.altitudeM
        val high = after.altitudeM
        point.copy(altitudeM = if (low != null && high != null) low + (high - low) * share else point.altitudeM)
    }
}

private const val POINT_BYTES = 32
private const val DEGREE_SCALE = 1e7

internal fun List<TrackPoint>.packPoints(): ByteArray {
    val buffer = ByteBuffer.allocate(size * POINT_BYTES)
    forEach {
        buffer.putLong(it.atMillis)
            .putInt((it.latitude * DEGREE_SCALE).roundToInt()).putInt((it.longitude * DEGREE_SCALE).roundToInt())
            .putFloat(it.altitudeM ?: Float.NaN).putFloat(it.distanceM.toFloat())
            .putInt(it.movingMillis.toInt()).putFloat(it.speedMps)
    }
    return buffer.array()
}

internal fun ByteArray.unpackPoints(): List<TrackPoint> {
    val buffer = ByteBuffer.wrap(this)
    return List(size / POINT_BYTES) {
        TrackPoint(
            atMillis = buffer.getLong(),
            latitude = buffer.getInt() / DEGREE_SCALE,
            longitude = buffer.getInt() / DEGREE_SCALE,
            altitudeM = buffer.getFloat().takeUnless { it.isNaN() },
            distanceM = buffer.getFloat().toDouble(),
            movingMillis = buffer.getInt().toLong(),
            speedMps = buffer.getFloat(),
        )
    }
}
