package app.meel.core.data

import app.meel.core.model.RunEvent
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.BestEffort
import app.meel.core.model.ClimbSource
import app.meel.core.model.Cut
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Position
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Analysis
import app.meel.core.tracking.Cutting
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

/** What became of an activity from a file. */
enum class AddResult { ADDED, UPDATED, ALREADY_HERE }

@Singleton
class ActivityRepository @Inject internal constructor(private val dao: ActivityDao, private val journal: JournalDao) {
    val activities: Flow<List<Activity>> = dao.all().map { rows -> rows.map { it.activity } }

    /** Fastest run for each standard distance. */
    val bests: Flow<List<BestEffort>> = dao.bests()

    fun activity(id: Long): Flow<Activity?> = dao.observe(id).map { it?.activity }

    suspend fun laps(id: Long): List<Lap> = journal.laps(id).map { it.lap }

    /**
     * Saves an activity from a file, without ever counting one twice or losing part of it.
     *
     * The start is the id, so the same file again finds its activity, which then gets the measurements but keeps what
     * the person wrote. A file that holds less than is here changes nothing. Neither does one for the same time under
     * another start, like the export of a recording, whose first position comes after its start.
     */
    suspend fun add(activity: Activity, points: List<TrackPoint>): AddResult {
        val old = dao.observe(activity.id).first()?.activity
        if (old == null) {
            if (dao.all().first().any { it.activity.isSameTimeAs(activity) }) return AddResult.ALREADY_HERE
            save(activity, points)
            return AddResult.ADDED
        }
        val before = points(old.id)
        val holdsLess = before.isNotEmpty() && (
            points.size < before.size || points.last().atMillis < before.last().atMillis ||
                activity.distanceM < before.last().distanceM - ROUNDING_M
            )
        if (holdsLess) return AddResult.ALREADY_HERE
        val merged = activity.copy(
            type = old.type, title = old.title, note = old.note, effort = old.effort, zoneId = old.zoneId, steps = old.steps,
            averageHeart = old.averageHeart, maxHeart = old.maxHeart, heartZones = old.heartZones, shoeId = old.shoeId,
        ).keepingEntered(old)
        save(merged, points)
        return AddResult.UPDATED
    }

    /** Nobody does two activities at once, so two that share most of the shorter one's time are one and the same. */
    private fun Activity.isSameTimeAs(other: Activity): Boolean {
        val shared = minOf(endedAtMillis, other.endedAtMillis) - maxOf(startedAtMillis, other.startedAtMillis)
        val shorter = minOf(endedAtMillis - startedAtMillis, other.endedAtMillis - other.startedAtMillis)
        return shared > 0 && shared * 2 > shorter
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
        val readings = heart(sessionId)
        val heart = HeartRate.during(events, readings)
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
            else Analysis.climb(points.mapNotNull { it.altitudeM?.toDouble() }, ClimbSource.TERRAIN),
            climbSource = when {
                !hasRoute -> ClimbSource.NONE
                terrain.isEmpty() -> ClimbSource.GPS
                else -> ClimbSource.TERRAIN
            },
            steps = run.steps,
            shoeId = old?.shoeId,
            hasRoute = hasRoute,
            averageHeart = HeartRate.average(heart),
            maxHeart = heart.maxOfOrNull { it.bpm },
            // Without the readings, as after a restore, what was counted before stays.
            heartZones = HeartRate.zones(events, readings, journal.maxHeartRate()) ?: old?.heartZones,
        ).let { if (old == null) it else it.keepingEntered(old) }
        if (!hasRoute) {
            dao.deleteStream(sessionId)
            dao.deleteEfforts(sessionId)
        }
        save(activity, points)
        journal.finish(sessionId, Analysis.VERSION)
        sessionId
    }

    /** Counts the zones again after the maximum heart rate changed, wherever the readings are still on this phone. */
    suspend fun refreshHeartZones() = withContext(Dispatchers.Default) {
        val max = journal.maxHeartRate()
        dao.all().first().map { it.activity }.filter { it.averageHeart != null }.forEach { activity ->
            val zones = HeartRate.zones(journal.events(activity.id).map { it.event }, heart(activity.id), max) ?: return@forEach
            // Read again, because the person may have edited it meanwhile.
            dao.observe(activity.id).first()?.activity?.let { dao.save(ActivityEntity(it.copy(heartZones = zones))) }
        }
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
        dao.saveTerrain(ActivityStreamEntity(id, withContext(Dispatchers.Default) { corrected.packPoints() }), Analysis.climbAlong(corrected, ClimbSource.TERRAIN))
        return corrected
    }

    /**
     * Puts what [cut] leaves in the place of an activity and returns the new ids, the earliest first. Empty, with
     * nothing changed, when the cut cannot be made.
     *
     * The raw log of a recording goes, so computing it again cannot bring back what was taken away. Each part gets an
     * id of its own, also one that starts where the activity did, so that importing the original file again finds the
     * time taken and leaves the parts alone.
     */
    suspend fun cut(id: Long, cut: Cut): List<Long> = dao.atomically {
        val old = dao.get(id)?.activity ?: return@atomically emptyList()
        val pieces = Cutting.apply(cut, old, points(id), laps(id), heart(id))
        if (pieces.isEmpty()) return@atomically emptyList()
        delete(id)
        pieces.map { piece ->
            var newId = piece.activity.id
            while (newId == id || dao.get(newId) != null) newId++
            // Time in the zones is counted again from this part's own readings. A pause holds none, and a reading lasts only a little.
            val span = listOf(RunEvent(piece.activity.startedAtMillis, true, null), RunEvent(piece.activity.endedAtMillis, false, null))
            val zones = HeartRate.zones(span, piece.heart, journal.maxHeartRate())
            save(piece.activity.copy(id = newId, heartZones = zones), piece.points)
            save(newId, piece.laps)
            if (piece.heart.isNotEmpty()) {
                // Readings hang on a session. One that counts as computed by every engine is never computed again.
                journal.start(LiveSessionEntity(newId, old.type, isFinished = true, engineVersion = Int.MAX_VALUE))
                journal.appendHeart(piece.heart.map { HeartSampleEntity(newId, it) })
            }
            newId
        }
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        journal.delete(id)
        journal.deleteLaps(id)
    }

    companion object {
        private const val MOST_COMPARED = 60
        /** Stored points hold their distance less exactly than the activity does. */
        private const val ROUNDING_M = 1.0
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
