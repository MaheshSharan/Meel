package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.HeartSample
import app.meel.core.model.HeartZones
import app.meel.core.model.Lap
import app.meel.core.model.Plan
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.model.RunEvent
import app.meel.core.model.Shoe
import app.meel.core.model.StepHour
import app.meel.core.model.StepSample
import app.meel.core.model.TrackPoint
import app.meel.core.security.Passwords
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The real database in memory. Sealing needs Android's native code, so the round trip starts below it. */
class BackupRoundTripTest {
    private val phone = database()
    private val other = database()

    private val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val activity = Activity(
        id = midnight, type = ActivityType.RUN, title = "Loop", note = "Windy", effort = 6, endedAtMillis = midnight + 60_000,
        zoneId = "Asia/Kolkata", distanceM = 200.0, movingMillis = 55_000, hasRoute = true, hasEnteredMeasures = true,
        heartZones = HeartZones(listOf(1_000, 2_000, 0, 0, 3_000)), shoeId = 7,
    )
    private val points = listOf(
        TrackPoint(midnight, 12.0, 77.0, 900f, 0.0, 0, 0f),
        TrackPoint(midnight + 60_000, 12.001, 77.001, 901f, 200.0, 55_000, 3f),
    )
    private val lap = Lap(1, 55_000, 55_000, 200.0)

    @After
    fun close() {
        phone.close()
        other.close()
    }

    @Test
    fun `everything comes back on another phone`() = runBlocking {
        fill(phone)
        phone.shoes().save(ShoeEntity(Shoe(7, "Blue pair")))
        backup(other).restore(opened(phone))

        assertEquals("Asha", other.profile().get()?.profile?.name)
        assertEquals(listOf(Shoe(7, "Blue pair")), ShoeRepository(other.shoes()).shoes.first())
        assertEquals(listOf("Home"), other.profile().zones().first().map { it.zone.name })
        assertEquals(activity, repository(other).activity(activity.id).first())
        assertEquals(points, repository(other).points(activity.id))
        assertEquals(listOf(lap), repository(other).laps(activity.id))
        assertEquals(listOf("Loop"), RouteRepository(other.routes()).routes.first().map { it.name })
        assertEquals(2, RouteRepository(other.routes()).way(activity.id).size)
        assertEquals(500L, StepRepository(other.steps()).days(LocalDate.now(), LocalDate.now()).first()[LocalDate.now()])
    }

    @Test
    fun `a file that fails partway through restoring leaves the phone as it was`() = runBlocking {
        fill(phone)
        val bytes = packed(phone)
        fill(other)
        other.profile().save(PrivacyZoneEntity(PrivacyZone(3, "Work", 1.0, 1.0, 100)))
        var readings = 0
        // Sound when it is shown, cut short by the time it is restored.
        val file = scanBackup { (if (readings++ == 0) bytes else bytes.copyOf(bytes.size - 40)).inputStream() }

        assertThrows(IOException::class.java) { runBlocking { backup(other).restore(file) } }

        assertEquals(listOf("Home", "Work"), other.profile().zones().first().map { it.zone.name })
        assertEquals(activity, repository(other).activity(activity.id).first())
    }

    @Test
    fun `a backup from an earlier version restores`() = runBlocking {
        val document = """
            {"version":2,"profile":{"createdAtMillis":1,"name":"Asha"},"zones":[],"stepHours":[{"startMillis":$midnight,"steps":500}],
            "activities":[{"activity":{"id":5,"type":"RUN","title":"Old run","endedAtMillis":9,"zoneId":"UTC","distanceM":1.0,"movingMillis":4}}],
            "routes":[{"id":5,"name":"Loop","distanceM":1.0,"points":"AAAAAAAAAAA="}]}
        """
        val bytes = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(document.encodeToByteArray()) } }.toByteArray()
        val records = recordsOfDocument(bytes.inputStream())

        backup(other).restore(scanBackup { records.inputStream() })

        assertEquals("Old run", repository(other).activity(5).first()?.title)
        assertEquals(listOf("Loop"), RouteRepository(other.routes()).routes.first().map { it.name })
        assertEquals(500L, StepRepository(other.steps()).days(LocalDate.now(), LocalDate.now()).first()[LocalDate.now()])
    }

    @Test
    fun `steps older than the screens look back are kept`() = runBlocking {
        fill(phone)
        val old = LocalDate.now().minusYears(8)
        StepRepository(phone.steps()).raise(mapOf(old to 1_234L))

        backup(other).restore(opened(phone))

        assertEquals(1_234L, StepRepository(other.steps()).days(old, old).first()[old])
    }

    @Test
    fun `packing and restoring tell how far they are`() = runBlocking {
        fill(phone)
        val packing = mutableListOf<Float>()
        val bytes = ByteArrayOutputStream().also { backup(phone).pack(it) { share -> packing += share } }.toByteArray()
        val restoring = mutableListOf<Float>()

        backup(other).restore(scanBackup { CountedStream(bytes.inputStream(), bytes.size.toLong(), it) }) { restoring += it }

        assertEquals(listOf(0.5f, 1f), packing)
        assertEquals(1f, restoring.last())
        assertEquals(restoring.sorted(), restoring)
    }

    @Test
    fun `logs from before the restore are gone`() = runBlocking {
        fill(phone)
        fill(other)
        val old = 7L
        other.journal().start(LiveSessionEntity(old, ActivityType.WALK))
        other.journal().append(LiveEventEntity(old, RunEvent(old, true, null)))
        other.journal().append(listOf(LiveFixEntity(old, Fix(old, old, 1.0, 1.0, 5f, null, null, null, null, null, null, null))))
        other.journal().appendHeart(listOf(HeartSampleEntity(old, HeartSample(old, 120))))
        other.journal().finish(old, 1)
        other.steps().save(StepSampleEntity(StepSample(midnight + 1, 1, 0)))
        other.steps().save(StepSampleEntity(StepSample(midnight + 2, 1, 9_000)))

        backup(other).restore(opened(phone))

        assertTrue(other.journal().outdated(Int.MAX_VALUE).isEmpty())
        assertTrue(other.journal().events(old).isEmpty())
        assertTrue(other.journal().fixes(old).isEmpty())
        assertTrue(other.journal().heart(old).isEmpty())
        assertTrue(other.steps().samples(0, Long.MAX_VALUE).first().isEmpty())
    }

    @Test
    fun `an unsaved activity stops the restore and nothing is touched`() = runBlocking {
        fill(phone)
        val file = opened(phone)
        other.journal().start(LiveSessionEntity(9, ActivityType.RUN, Plan().toJson()))
        other.journal().append(LiveEventEntity(9, RunEvent(9, true, null)))

        assertThrows(RecordingInProgressException::class.java) { runBlocking { backup(other).restore(file) } }

        assertEquals(1, other.journal().events(9).size)
        assertEquals(null, other.profile().get())
    }

    private suspend fun packed(database: MeelDatabase) = ByteArrayOutputStream().also { backup(database).pack(it) }.toByteArray()

    private suspend fun opened(database: MeelDatabase): OpenedBackup {
        val bytes = packed(database)
        return scanBackup { bytes.inputStream() }
    }

    private suspend fun fill(database: MeelDatabase) {
        database.profile().save(ProfileEntity(Profile(1, "Asha")))
        database.profile().save(PrivacyZoneEntity(PrivacyZone(2, "Home", 12.0, 77.0, 200)))
        repository(database).save(activity, points)
        repository(database).save(activity.id, listOf(lap))
        RouteRepository(database.routes()).save(activity.id, "Loop", points)
        database.steps().save(listOf(StepHourEntity(StepHour(midnight, 500))))
    }

    private fun repository(database: MeelDatabase) = ActivityRepository(database.activities(), database.journal())

    private fun backup(database: MeelDatabase) = Backup(database, StepRepository(database.steps()), Passwords())

    private fun database() = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
}
