package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.Fix
import app.meel.core.model.Plan
import app.meel.core.model.RunEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recordings computed again, as after a better engine. */
class RecomputeTest {
    private val database = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
    private val repository = ActivityRepository(database.activities(), database.journal())
    private val journal = RunJournal(database.journal())

    @After
    fun close() = database.close()

    private fun fix(second: Int) = Fix(
        START + second * 1_000L, second * 1_000_000_000L, 12.0 + 3.0 * second.coerceAtMost(60) / 111_000, 77.0, 5f, 900.0, 5f, null,
        speedMps = if (second <= 60) 3f else 0f, speedAccuracyMps = 0.5f, bearingDeg = 0f, stepCounter = null,
    )

    /** Sixty seconds of running north, then sixty standing still. */
    private val runThenStand = (1..120).map(::fix)

    private suspend fun record(fixes: List<Fix>, hasAutoPause: Boolean = false) {
        journal.start(JournalSession(START, ActivityType.RUN, Plan(), hasAutoPause))
        journal.append(START, RunEvent(START, true, null))
        journal.append(START, fixes)
        journal.append(START, RunEvent(START + 121_000, false, null))
        repository.saveRecording(START, ActivityType.RUN)
    }

    private suspend fun computeAgain() {
        database.journal().finish(START, 0)
        repository.refreshRecordings()
    }

    private suspend fun saved() = repository.activity(START).first()!!

    @Test
    fun `what the person typed stays`() = runBlocking {
        record(emptyList())
        val typed = saved().copy(title = "Treadmill", distanceM = 5_000.0, movingMillis = 1_800_000, endedAtMillis = START + 1_800_000, hasEnteredMeasures = true)
        repository.save(typed)

        computeAgain()

        assertEquals(typed, saved())
    }

    @Test
    fun `measures nobody typed are computed again`() = runBlocking {
        record(runThenStand)
        val computed = saved()
        repository.save(computed.copy(distanceM = 1.0))

        computeAgain()

        assertEquals(computed, saved())
    }

    @Test
    fun `auto-pause is as it was at the start`() = runBlocking {
        record(runThenStand, hasAutoPause = true)
        val paused = saved().movingMillis
        computeAgain()
        assertEquals(paused, saved().movingMillis)
        assertTrue(paused < 90_000)

        database.journal().delete(START)
        database.activities().delete(START)
        record(runThenStand, hasAutoPause = false)
        computeAgain()
        assertTrue(saved().movingMillis > 110_000)
    }

    @Test
    fun `terrain heights and their climb stay`() = runBlocking {
        record(runThenStand)
        val points = repository.points(START)
        assertEquals(ClimbSource.GPS, saved().climbSource)
        repository.applyTerrain(START, points, points.indices.map { 100.0 + it })
        val terrain = saved()

        computeAgain()

        assertEquals(terrain, saved())
        assertEquals(points.indices.map { 100f + it }, repository.points(START).map { it.altitudeM })
    }

    @Test
    fun `a recording without a route has no climb`() = runBlocking {
        record(emptyList())
        computeAgain()
        assertNull(saved().climbM)
    }

    private companion object {
        const val START = 1_000_000L
    }
}
