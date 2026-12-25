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
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject

/** Backups before this version can hold wrong day totals, see [DROP_STALE_DAYS]. */
private const val CLEAN_DAYS_VERSION = 2

@Serializable
private class BackupContent(
    val version: Int = 1,
    val profile: Profile,
    val zones: List<PrivacyZone>,
    val activities: List<BackupActivity>,
    val stepHours: List<StepHour>,
    /** Steps by day since 1970. Missing in backups from 0.1. */
    val stepDays: Map<Long, Long> = emptyMap(),
    val routes: List<BackupRoute> = emptyList(),
)

@Serializable
private class BackupRoute(val id: Long, val name: String, val distanceM: Double, val points: String)

@Serializable
private class BackupActivity(val activity: Activity, val points: String? = null, val laps: List<Lap> = emptyList())

/**
 * One encrypted file with everything except the raw GPS and heart rate logs.
 * shortcut: built in memory, stream it if people reach thousands of runs
 */
class Backup @Inject internal constructor(
    private val database: MeelDatabase,
    private val steps: StepRepository,
    private val passwords: Passwords,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun create(password: String): ByteArray = withContext(Dispatchers.Default) {
        val activities = database.activities().all().first().map { row ->
            val points = database.activities().stream(row.activity.id)?.points
            BackupActivity(row.activity, points?.let { Base64.getEncoder().encodeToString(it) }, database.journal().laps(row.activity.id).map { it.lap })
        }
        val content = BackupContent(
            version = CLEAN_DAYS_VERSION,
            profile = checkNotNull(database.profile().get()).profile,
            zones = database.profile().zones().first().map { it.zone },
            activities = activities,
            stepHours = database.steps().hours(0, Long.MAX_VALUE).first().map { it.hour },
            stepDays = LocalDate.now().let { steps.days(it.minusYears(5), it).first() }.mapKeys { it.key.toEpochDay() },
            routes = database.routes().all().first().map { BackupRoute(it.id, it.name, it.distanceM, Base64.getEncoder().encodeToString(it.points)) },
        )
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { it.write(json.encodeToString(content).encodeToByteArray()) }
        passwords.seal(packed.toByteArray(), password)
    }

    /** Replaces everything on this phone, all or nothing. */
    suspend fun restore(file: ByteArray, password: String) = withContext(Dispatchers.Default) {
        val plain = GZIPInputStream(passwords.open(file, password).inputStream()).use { it.readBytes() }
        val content = json.decodeFromString<BackupContent>(plain.decodeToString())
        database.withWriteTransaction {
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
            content.routes.forEach { database.routes().save(SavedRouteEntity(it.id, it.name, it.distanceM, Base64.getDecoder().decode(it.points))) }
            val repository = ActivityRepository(database.activities(), database.journal())
            content.activities.forEach { item ->
                repository.save(item.activity, item.points?.let { Base64.getDecoder().decode(it).unpackPoints() }.orEmpty())
                repository.save(item.activity.id, item.laps)
            }
        }
    }
}
