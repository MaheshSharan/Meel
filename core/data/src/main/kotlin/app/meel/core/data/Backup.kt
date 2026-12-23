package app.meel.core.data

import androidx.room3.withWriteTransaction
import app.meel.core.model.Activity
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
import java.time.ZoneId
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject

@Serializable
private class BackupContent(
    val version: Int = 1,
    val profile: Profile,
    val zones: List<PrivacyZone>,
    val activities: List<BackupActivity>,
    val stepHours: List<StepHour>,
)

@Serializable
private class BackupActivity(val activity: Activity, val points: String? = null)

/**
 * One encrypted file with everything except the raw GPS logs.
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
            BackupActivity(row.activity, points?.let { Base64.getEncoder().encodeToString(it) })
        }
        val content = BackupContent(
            profile = checkNotNull(database.profile().get()).profile,
            zones = database.profile().zones().first().map { it.zone },
            activities = activities,
            stepHours = allStepHours(),
        )
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { it.write(json.encodeToString(content).encodeToByteArray()) }
        passwords.seal(packed.toByteArray(), password)
    }

    /** Replaces everything on this phone. Nothing changes when the file or password is wrong. */
    suspend fun restore(file: ByteArray, password: String) = withContext(Dispatchers.Default) {
        val plain = GZIPInputStream(passwords.open(file, password).inputStream()).use { it.readBytes() }
        val content = json.decodeFromString<BackupContent>(plain.decodeToString())
        database.withWriteTransaction {
            database.activities().clear()
            database.profile().clearProfile()
            database.profile().clearZones()
            database.steps().clearHours()
            database.profile().save(ProfileEntity(content.profile.copy(isSignedIn = true, isSetUp = true, hasAppLock = false)))
            content.zones.forEach { database.profile().save(PrivacyZoneEntity(it)) }
            database.steps().save(content.stepHours.map { StepHourEntity(it) })
        }
        val repository = ActivityRepository(database.activities(), database.journal())
        content.activities.forEach { item ->
            repository.save(item.activity, item.points?.let { Base64.getDecoder().decode(it).unpackPoints() }.orEmpty())
        }
    }

    /** Includes days known only from the counter, stored at noon of that day. */
    private suspend fun allStepHours(): List<StepHour> {
        val logged = database.steps().hours(0, Long.MAX_VALUE).first().map { it.hour }
        val zone = ZoneId.systemDefault()
        val byDay = logged.groupBy { java.time.Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }
        val today = java.time.LocalDate.now()
        val missing = steps.days(today.minusYears(5), today).first().mapNotNull { (day, total) ->
            val extra = total - byDay[day].orEmpty().sumOf { it.steps }
            if (extra > 0) StepHour(day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli() + 1, extra) else null
        }
        return logged + missing
    }
}
