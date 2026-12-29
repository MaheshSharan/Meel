package app.meel.core.data

import androidx.room3.withWriteTransaction
import app.meel.core.model.Activity
import app.meel.core.model.Lap
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.model.Shoe
import app.meel.core.model.StepHour
import app.meel.core.security.NewerFormatException
import app.meel.core.security.Passwords
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.Writer
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/** The newest content this app writes and reads. Raise it when an older app would lose something by restoring. */
private const val FORMAT_VERSION = 4

/** The newest content that came as one document, in [BackupContent]. */
private const val DOCUMENT_VERSION = 2

/** Backups before this version can hold wrong day totals, see [DROP_STALE_DAYS]. */
private const val CLEAN_DAYS_VERSION = 2

private const val HOURS_PER_RECORD = 1_000

/** One line of a backup. The [BackupHead] comes first, the others follow in any order and number. */
@Serializable
internal sealed interface BackupRecord

@Serializable
@SerialName("head")
internal class BackupHead(
    val version: Int,
    val createdAtMillis: Long? = null,
    val profile: Profile,
    val zones: List<PrivacyZone>,
    /** Steps by day since 1970. */
    val stepDays: Map<Long, Long> = emptyMap(),
) : BackupRecord

@Serializable
@SerialName("hours")
internal class BackupHours(val hours: List<StepHour>) : BackupRecord

@Serializable
@SerialName("shoes")
internal class BackupShoes(val shoes: List<Shoe>) : BackupRecord

@Serializable
@SerialName("route")
internal class BackupRoute(val id: Long, val name: String, val distanceM: Double, val points: String) : BackupRecord

@Serializable
@SerialName("activity")
internal class BackupActivity(val activity: Activity, val points: String? = null, val laps: List<Lap> = emptyList()) : BackupRecord

/** Earlier versions put everything into one document. */
@Serializable
internal class BackupContent(
    val version: Int = 1,
    /** When the file was made. Missing in older backups. */
    val createdAtMillis: Long? = null,
    val profile: Profile,
    val zones: List<PrivacyZone>,
    val activities: List<BackupActivity>,
    val stepHours: List<StepHour>,
    /** Missing in backups from 0.1. */
    val stepDays: Map<Long, Long> = emptyMap(),
    val routes: List<BackupRoute> = emptyList(),
)

/** Opening or restoring needs more memory than the phone gives, which only a file from an earlier version should. */
class BackupTooLargeException : Exception()

/** Made by a later Meel, so restoring it here could lose what this one does not know. */
class NewerBackupException : Exception()

/** All that is read first, since a later version may not fit the rest. */
@Serializable
private class BackupHeader(val version: Int = 1)

/** Restoring now would erase the log of the activity being recorded. */
class RecordingInProgressException : Exception()

/** A backup that was read from end to end, waiting for the go-ahead to restore it. */
class OpenedBackup internal constructor(
    val createdAtMillis: Long?,
    val activities: Int,
    val routes: Int,
    val stepDays: Int,
    val zones: Int,
    val hasAppLock: Boolean,
    /** Opens the packed records from the start, telling how far reading has come where that is known. */
    internal val records: (OnShare) -> InputStream,
)

private val json = Json { ignoreUnknownKeys = true }

/**
 * Hands over the records one by one, so only one of them is in memory. Throws an IllegalArgumentException for a
 * broken one and [NewerBackupException] for a later version.
 */
internal inline fun readRecords(packed: InputStream, take: (BackupRecord) -> Unit) {
    GZIPInputStream(packed).bufferedReader().use { reader ->
        var line = reader.readLine()
        if (line != null) checkVersion(line)
        while (line != null) {
            take(decodeRecord(line))
            line = reader.readLine()
        }
    }
}

private fun checkVersion(head: String) {
    if (json.decodeFromString<BackupHeader>(head).version > FORMAT_VERSION) throw NewerBackupException()
}

private fun decodeRecord(line: String): BackupRecord = json.decodeFromString(line)

/** Reads everything once, so a broken file fails here, and counts what it holds. */
internal fun scanBackup(onShare: OnShare = {}, records: (OnShare) -> InputStream): OpenedBackup {
    val decoder = Base64.getDecoder()
    var head: BackupHead? = null
    var activities = 0
    var routes = 0
    readRecords(records(onShare)) { record ->
        require((record is BackupHead) == (head == null)) { "The head belongs first, once" }
        when (record) {
            is BackupHead -> head = record
            is BackupActivity -> {
                record.points?.let(decoder::decode)
                activities++
            }
            is BackupRoute -> {
                decoder.decode(record.points)
                routes++
            }
            is BackupHours, is BackupShoes -> Unit
        }
    }
    val found = requireNotNull(head) { "Empty backup" }
    return OpenedBackup(found.createdAtMillis, activities, routes, found.stepDays.size, found.zones.size, found.profile.hasAppLock, records)
}

private fun Writer.record(record: BackupRecord) {
    write(json.encodeToString<BackupRecord>(record))
    write("\n")
}

/** A document from an earlier version as the records of today, packed the same way. */
@OptIn(ExperimentalSerializationApi::class)
internal fun recordsOfDocument(packed: InputStream): ByteArray {
    val content = GZIPInputStream(packed).use { json.decodeFromStream<BackupContent>(it) }
    if (content.version > DOCUMENT_VERSION) throw NewerBackupException()
    val bytes = ByteArrayOutputStream()
    GZIPOutputStream(bytes).bufferedWriter().use { out ->
        out.record(BackupHead(content.version, content.createdAtMillis, content.profile, content.zones, content.stepDays))
        out.record(BackupHours(content.stepHours))
        content.routes.forEach { out.record(it) }
        content.activities.forEach { out.record(it) }
    }
    return bytes.toByteArray()
}

/**
 * One encrypted file with everything except the raw GPS and heart rate logs. It is written and read record by
 * record, so its size is not bounded by the memory of the phone.
 */
class Backup @Inject internal constructor(
    private val database: MeelDatabase,
    private val steps: StepRepository,
    private val passwords: Passwords,
) {
    /** Writes a new backup to [output] and closes it. */
    suspend fun create(password: String, output: OutputStream, onShare: OnShare = {}) = pack(passwords.seal(output, password), onShare)

    /** The content of a backup before it is sealed. */
    internal suspend fun pack(output: OutputStream, onShare: OnShare = {}) = withContext(Dispatchers.IO) {
        val encoder = Base64.getEncoder()
        GZIPOutputStream(output).bufferedWriter().use { out ->
            out.record(
                BackupHead(
                    version = FORMAT_VERSION,
                    createdAtMillis = System.currentTimeMillis(),
                    profile = checkNotNull(database.profile().get()).profile,
                    zones = database.profile().zones().first().map { it.zone },
                    stepDays = steps.days(LocalDate.ofEpochDay(0), LocalDate.now()).first().mapKeys { it.key.toEpochDay() },
                ),
            )
            database.steps().hours(0, Long.MAX_VALUE).first().map { it.hour }.chunked(HOURS_PER_RECORD)
                .forEach { out.record(BackupHours(it)) }
            out.record(BackupShoes(database.shoes().all().first().map { it.shoe }))
            val routes = database.routes().ids()
            val activities = database.activities().all().first()
            // Routes and activities are what takes the time.
            val total = (routes.size + activities.size).toFloat()
            var done = 0
            routes.forEach { id ->
                database.routes().get(id)?.let { out.record(BackupRoute(it.id, it.name, it.distanceM, encoder.encodeToString(it.points))) }
                onShare(++done / total)
            }
            activities.forEach { row ->
                val points = database.activities().stream(row.activity.id)?.points
                val laps = database.journal().laps(row.activity.id).map { it.lap }
                out.record(BackupActivity(row.activity, points?.let(encoder::encodeToString), laps))
                onShare(++done / total)
            }
        }
    }

    /**
     * Reads the whole of [file] and changes nothing. The file has to stay until [restore] is over.
     * Throws [app.meel.core.security.WrongPasswordException], an IllegalArgumentException when it is not a backup,
     * [NewerBackupException] or [BackupTooLargeException].
     */
    suspend fun open(file: File, password: String, onShare: OnShare = {}): OpenedBackup = withContext(Dispatchers.IO) {
        val unseal = passwords.unsealer(password)
        try {
            val head = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
            if (passwords.isOneBlock(head)) {
                val records = file.inputStream().use { recordsOfDocument(unseal(it)) }
                scanBackup { records.inputStream() }
            } else {
                scanBackup(onShare) { unseal(CountedStream(file.inputStream(), file.length(), it)) }
            }
        } catch (_: NewerFormatException) {
            throw NewerBackupException()
        } catch (_: OutOfMemoryError) {
            throw BackupTooLargeException()
        }
    }

    /** Replaces everything on this phone, all or nothing. Throws [RecordingInProgressException] while an activity is not saved yet. */
    suspend fun restore(backup: OpenedBackup, onShare: OnShare = {}) = withContext(Dispatchers.IO) {
        val decoder = Base64.getDecoder()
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
            database.shoes().clear()
            val repository = ActivityRepository(database.activities(), database.journal())
            // A failure anywhere, also a file that no longer checks out, undoes all of it.
            readRecords(backup.records(onShare)) { record ->
                when (record) {
                    is BackupHead -> {
                        database.profile().save(ProfileEntity(record.profile.copy(isSignedIn = true, isSetUp = true, hasAppLock = false)))
                        record.zones.forEach { database.profile().save(PrivacyZoneEntity(it)) }
                        database.steps().raiseDays(record.stepDays)
                        if (record.version < CLEAN_DAYS_VERSION) database.steps().dropStaleDays()
                    }
                    is BackupHours -> database.steps().save(record.hours.map { StepHourEntity(it) })
                    is BackupShoes -> record.shoes.forEach { database.shoes().save(ShoeEntity(it)) }
                    is BackupRoute -> database.routes().save(SavedRouteEntity(record.id, record.name, record.distanceM, decoder.decode(record.points)))
                    is BackupActivity -> {
                        repository.save(record.activity, record.points?.let { decoder.decode(it).unpackPoints() }.orEmpty())
                        repository.save(record.activity.id, record.laps)
                    }
                }
            }
        }
    }
}
