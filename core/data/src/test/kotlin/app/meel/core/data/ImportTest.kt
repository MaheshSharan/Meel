package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.TrackPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** Activities from a file that may already be here. */
class ImportTest {
    private val database = Room.inMemoryDatabaseBuilder(ContextWrapper(null), MeelDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()
    private val repository = ActivityRepository(database.activities(), database.journal())

    @After
    fun close() = database.close()

    /** A point a second from [from] to [until], 3 m apart, as reading a file gives them. */
    private fun file(from: Int, until: Int): Pair<Activity, List<TrackPoint>> {
        val points = (from..until).map { s ->
            TrackPoint(s * 1_000L, 12.0 + s * 3.0 / 111_000, 77.0, null, (s - from) * 3.0, (s - from) * 1_000L, 3f)
        }
        val activity = Activity(
            id = from * 1_000L, type = ActivityType.RUN, title = "From a file", endedAtMillis = until * 1_000L, zoneId = "UTC",
            distanceM = points.last().distanceM, movingMillis = points.last().movingMillis, hasRoute = true,
        )
        return activity to points
    }

    private suspend fun add(file: Pair<Activity, List<TrackPoint>>) = repository.add(file.first, file.second)

    private suspend fun all() = repository.activities.first()

    @Test
    fun `a file for the time of an activity already here adds no second one`() = runBlocking {
        // Recorded in the app: it starts before the first position.
        val recorded = file(100, 700).first.copy(id = 97_000, title = "Morning run")
        repository.save(recorded, file(100, 700).second)

        assertEquals(AddResult.ALREADY_HERE, add(file(100, 700)))
        // The same export with its start cut off, as a privacy zone does.
        assertEquals(AddResult.ALREADY_HERE, add(file(200, 700)))
        assertEquals(listOf(recorded), all())
    }

    @Test
    fun `a shorter file never shortens an activity, the whole one updates it`() = runBlocking {
        assertEquals(AddResult.ADDED, add(file(100, 700)))
        repository.save(all().single().copy(title = "Kept"))
        val whole = all().single()

        assertEquals(AddResult.ALREADY_HERE, add(file(100, 500)))
        assertEquals(whole, all().single())
        assertEquals(601, repository.points(whole.id).size)

        assertEquals(AddResult.UPDATED, add(file(100, 800)))
        assertEquals("Kept" to 2_100.0, all().single().let { it.title to it.distanceM })
    }

    @Test
    fun `activities at other times are added, also back to back`() = runBlocking {
        add(file(100, 700))
        assertEquals(AddResult.ADDED, add(file(690, 1_300)))
        assertEquals(AddResult.ADDED, add(file(2_000, 2_600)))
        assertEquals(3, all().size)
    }
}
