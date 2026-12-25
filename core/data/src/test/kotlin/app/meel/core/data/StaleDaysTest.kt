package app.meel.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StaleDaysTest {
    private val today = LocalDate.now().toEpochDay()

    /** The day totals that are left after the update. */
    private fun after(vararg days: Pair<Long, Long>): Map<Long, Long> = BundledSQLiteDriver().open(":memory:").use { db ->
        db.execSQL("CREATE TABLE step_day (epochDay INTEGER NOT NULL, steps INTEGER NOT NULL, PRIMARY KEY(epochDay))")
        days.forEach { (day, steps) -> db.execSQL("INSERT INTO step_day VALUES ($day, $steps)") }
        runBlocking { StaleStepDays.migrate(db) }
        db.days()
    }

    private fun SQLiteConnection.days() = prepare("SELECT epochDay, steps FROM step_day").use { rows ->
        buildMap { while (rows.step()) put(rows.getLong(0), rows.getLong(1)) }
    }

    @Test
    fun `the latest total goes`() =
        assertEquals(mapOf(today - 1 to 7_343L), after(today - 1 to 7_343L, today to 7_400L))

    @Test
    fun `a total repeated from the day before goes`() =
        assertEquals(mapOf(today - 4 to 6_000L, today - 1 to 5_000L), after(today - 4 to 6_000L, today - 3 to 6_000L, today - 2 to 6_000L, today - 1 to 5_000L, today to 100L))

    @Test
    fun `an empty history stays empty`() = assertEquals(emptyMap<Long, Long>(), after())

    @Test
    fun `the same total after a gap stays`() =
        assertEquals(mapOf(today - 5 to 6_000L, today - 2 to 6_000L), after(today - 5 to 6_000L, today - 2 to 6_000L, today to 100L))
}
