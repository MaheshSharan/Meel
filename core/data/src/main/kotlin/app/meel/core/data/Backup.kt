package app.meel.core.data

import androidx.room3.withWriteTransaction
import app.meel.core.model.Activity
import app.meel.core.model.Lap
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.model.StepHour
import app.meel.core.security.Passwords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject

/** The newest file format this app writes and reads. Raise it when an older app would lose something by restoring. */
private const val FORMAT_VERSION = 2

/** Backups before this version can hold wrong day totals, see [DROP_STALE_DAYS]. */
private const val CLEAN_DAYS_VERSION = 2

@Serializable
internal class BackupContent(
    val version: Int = 1,
    /** When the file was made. Missing in older backups. */
    val createdAtMillis: Long? = null,
    val profile: Profile,
    val zones: List<PrivacyZone>,
    val activities: List<BackupActivity>,
    val stepHours: List<StepHour>,
    /** Steps by day since 1970. Missing in backups from 0.1. */
    val stepDays: Map<Long, Long> = emptyMap(),
    val routes: List<BackupRoute> = emptyList(),
)

@Serializable
internal class BackupRoute(val id: Long, val name: String, val distanceM: Double, val points: String)

@Serializable
internal class BackupActivity(val activity: Activity, val points: String? = null, val laps: List<Lap> = emptyList())

/** Restoring now would erase the log of the activity being recorded. */
class RecordingInProgressException : Exception()

/** The file, or what is packed in it, is more than this phone can hold in memory. */
class BackupTooLargeException : Exception()

/** Made by a later Meel, so restoring it here could lose what this one does not know. */
class NewerBackupException : Exception()

/** Restoring holds several copies of the content, so more than half of the app's memory can never work. */
internal fun memoryLimit() = Runtime.getRuntime().maxMemory() / 2

internal fun InputStream.readAtMost(limit: Long): ByteArray {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return bytes.toByteArray()
        if (bytes.size() + count > limit) throw BackupTooLargeException()
        bytes.write(buffer, 0, count)
    }
}

/** All that is read first, since a later format may not fit the rest. */
@Serializable
private class BackupHeader(val version: Int = 1)

/** A backup that was opened and read completely, waiting for the go-ahead to restore it. */
class OpenedBackup internal constructor(
    internal val content: BackupContent,
    /** The GPS points of each activity and the way of each route, in the order of [content]. */
    internal val points: List<ByteArray?>,
    internal val ways: List<ByteArray>,
) {
    val createdAtMillis get() = content.createdAtMillis
    val activities get() = content.activities.size
    val routes get() = content.routes.size
    val stepDays get() = content.stepDays.size
    val zones get() = content.zones.size
    val hasAppLock get() = content.profile.hasAppLock
}

private val json = Json { ignoreUnknownKeys = true }

/**
 * Reads everything out of an unsealed backup. Throws an IllegalArgumentException when any part of it is broken,
 * [NewerBackupException] or [BackupTooLargeException] when it cannot be taken in.
 */
internal fun readBackup(packed: ByteArray, limit: Long = memoryLimit()): OpenedBackup {
    val text = GZIPInputStream(packed.inputStream()).use { it.readAtMost(limit) }.decodeToString()
    if (json.decodeFromString<BackupHeader>(text).version > FORMAT_VERSION) throw NewerBackupException()
    val content = json.decodeFromString<BackupContent>(text)
    val decoder = Base64.getDecoder()
    return OpenedBackup(content, content.activities.map { item -> item.points?.let(decoder::decode) }, content.routes.map { decoder.decode(it.points) })
}

/**
 * One encrypted file with everything except the raw GPS and heart rate logs.
 * shortcut: built in memory, stream it if people reach thousands of runs
 */
class Backup @Inject internal constructor(
    private val database: MeelDatabase,
    private val steps: StepRepository,
    private val passwords: Passwords,
) {
    suspend fun create(password: String): ByteArray = passwords.seal(pack(), password)

    /** The content of a backup before it is sealed. */
    internal suspend fun pack(): ByteArray = withContext(Dispatchers.Default) {
        val activities = database.activities().all().first().map { row ->
            val points = database.activities().stream(row.activity.id)?.points
            BackupActivity(row.activity, points?.let { Base64.getEncoder().encodeToString(it) }, database.journal().laps(row.activity.id).map { it.lap })
        }
        val content = BackupContent(
            version = FORMAT_VERSION,
            createdAtMillis = System.currentTimeMillis(),
            profile = checkNotNull(database.profile().get()).profile,
            zones = database.profile().zones().first().map { it.zone },
            activities = activities,
            stepHours = database.steps().hours(0, Long.MAX_VALUE).first().map { it.hour },
            stepDays = steps.days(LocalDate.ofEpochDay(0), LocalDate.now()).first().mapKeys { it.key.toEpochDay() },
            routes = database.routes().all().first().map { BackupRoute(it.id, it.name, it.distanceM, Base64.getEncoder().encodeToString(it.points)) },
        )
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { it.write(json.encodeToString(content).encodeToByteArray()) }
        packed.toByteArray()
    }

    /** Opens a backup and changes nothing. Throws [app.meel.core.security.WrongPasswordException] or what [readBackup] does. */
    suspend fun open(source: InputStream, password: String): OpenedBackup = withContext(Dispatchers.IO) {
        try {
            readBackup(passwords.open(source.readAtMost(memoryLimit()), password))
        } catch (_: OutOfMemoryError) { // under the limit, yet more than is free right now
            throw BackupTooLargeException()
        }
    }

    /** Replaces everything on this phone, all or nothing. Throws [RecordingInProgressException] while an activity is not saved yet. */
    suspend fun restore(backup: OpenedBackup) = withContext(Dispatchers.Default) {
        val content = backup.content
        database.withWriteTransaction {
            if (database.journal().unfinished() != null) throw RecordingInProgressException()
            // Takes the events, positions and heart readings of every session with it.
            database.journal().clearSessions()
            database.steps().clearSamples()
            database.activities().clear()
            database.profile().clearProfile()
            database.profile().clearZones()
            database.steps().clearHours()
            database.steps().clearDays()
            database.journal().clearLaps()
            database.routes().clear()
            database.profile().save(ProfileEntity(content.profile.copy(isSignedIn = true, isSetUp = true, hasAppLock = false)))
            content.zones.forEach { database.profile().save(PrivacyZoneEntity(it)) }
            database.steps().save(content.stepHours.map { StepHourEntity(it) })
            database.steps().raiseDays(content.stepDays)
            if (content.version < CLEAN_DAYS_VERSION) database.steps().dropStaleDays()
            content.routes.zip(backup.ways).forEach { (route, way) -> database.routes().save(SavedRouteEntity(route.id, route.name, route.distanceM, way)) }
            val repository = ActivityRepository(database.activities(), database.journal())
            content.activities.zip(backup.points).forEach { (item, points) ->
                repository.save(item.activity, points?.unpackPoints().orEmpty())
                repository.save(item.activity.id, item.laps)
            }
        }
    }
}
