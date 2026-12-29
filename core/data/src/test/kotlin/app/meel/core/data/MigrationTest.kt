package app.meel.core.data

import android.content.ContextWrapper
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource
import app.meel.core.model.Plan
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Builds a database as each earlier version left it, from the exported schema, and opens it as the app does.
 * Room refuses it when the tables after migrating differ from the current ones.
 */
class MigrationTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.now().toEpochDay()

    @Test
    fun `from version 1`() = migrated(1) { db ->
        val profile = db.profile().get()!!.profile
        assertEquals("Asha", profile.name)
        // A stopwatch must not stop by itself, so the update turns it off.
        assertEquals(false, profile.hasAutoPause)
        assertEquals(false, profile.hasAutoLap)
        assertEquals(MapSource.OPEN to MapLook.STANDARD, profile.mapSource to profile.mapLook)
        assertEquals(0, db.journal().unfinished()!!.engineVersion)
        assertEquals(Plan(targetM = 5000.0), db.journal().unfinished()!!.plan?.let(Plan::fromJson))
    }

    @Test
    fun `from version 2`() = migrated(2) { db ->
        assertEquals(true, db.profile().get()!!.profile.hasAutoPause)
        assertEquals(Plan(targetM = 5000.0), db.journal().unfinished()!!.plan?.let(Plan::fromJson))
        assertEquals(2, db.journal().unfinished()!!.engineVersion)
        assertEquals(400L, db.journal().laps(ID).single().lap.totalMillis)
        assertEquals(listOf(today - 1), stepDays(db))
    }

    @Test
    fun `from version 3`() = migrated(3) { db ->
        assertEquals(listOf(today - 1), stepDays(db))
        kept(db)
    }

    @Test
    fun `from version 4`() = migrated(4) { db ->
        // Version 4 had already dropped the wrong totals, so both stay.
        assertEquals(listOf(today - 1, today), stepDays(db))
        kept(db)
    }

    @Test
    fun `from version 5`() = migrated(5) { db ->
        assertEquals("Asha", db.profile().get()!!.profile.name)
        assertEquals(PLAN, db.journal().unfinished()!!.plan)
    }

    @Test
    fun `from version 6`() = migrated(6) { db ->
        assertEquals(PLAN, db.journal().unfinished()!!.plan)
    }

    @Test
    fun `from version 7`() = migrated(7) { db ->
        assertNull(db.profile().get()!!.profile.maxHeartRate)
        assertNull(db.activities().observe(ID).first()!!.activity.heartZones)
    }

    @Test
    fun `from version 8`() = migrated(8) { db ->
        assertNull(db.activities().observe(ID).first()!!.activity.shoeId)
        assertEquals(emptyList<ShoeEntity>(), db.shoes().all().first())
    }

    @Test
    fun `from version 9`() = migrated(9) { db ->
        assertEquals(0, db.profile().get()!!.profile.avatar)
    }

    @Test
    fun `an update marks what computing again must keep`() {
        fun session(id: Int, engine: Int, plan: String, isFinished: Int) =
            "INSERT INTO live_session (id, type, isFinished, engineVersion, plan) VALUES ($id, 'RUN', $isFinished, $engine, $plan)"
        fun routeless(id: Int, distanceM: Int) =
            "INSERT INTO activity (id, type, title, note, endedAtMillis, zoneId, distanceM, movingMillis, climbSource, hasRoute) " +
                "VALUES ($id, 'RUN', 't', '', 9, 'UTC', $distanceM, 1, 'NONE', 0)"
        val intervals = "'{\"intervals\":{\"repeats\":1,\"workMillis\":1,\"restMillis\":1}}'"
        val extra = listOf(
            "UPDATE profile SET hasAutoPause = 1",
            session(10, 0, "NULL", 1), session(11, 2, "NULL", 1), session(12, 2, intervals, 1),
            routeless(10, 3000), routeless(11, 0), routeless(13, 3000),
        )
        migrated(6, extra) { db ->
            assertEquals(listOf(true, true, false), listOf(10L, 11L, 12L).map { db.journal().hasAutoPause(it) })
            // Entered by hand only when recorded here, without a route and yet with a distance.
            assertEquals(listOf(true, false, false, false), listOf(10L, 11L, 13L, ID).map { db.activities().observe(it).first()!!.activity.hasEnteredMeasures })
        }
    }

    private suspend fun kept(db: MeelDatabase) {
        assertNull(db.profile().get()!!.profile.esriKey)
        assertEquals(PLAN, db.journal().unfinished()!!.plan)
        assertEquals(150, db.activities().observe(ID).first()!!.activity.maxHeart)
        assertEquals("Loop", db.routes().get(ID)!!.name)
        assertEquals(1, db.journal().heart(ID).size)
    }

    private suspend fun stepDays(db: MeelDatabase) = db.steps().days(0, Long.MAX_VALUE).first().map { it.epochDay }.sorted()

    /** Fills a database of [version], opens it, checks what every version had, then runs [check]. */
    private fun migrated(version: Int, extra: List<String> = emptyList(), check: suspend (MeelDatabase) -> Unit) {
        val file = File(folder.root, "meel.db")
        BundledSQLiteDriver().open(file.path).use { db ->
            create(db, version)
            extra.forEach(db::execSQL)
        }
        val context = object : ContextWrapper(null) {
            override fun getApplicationContext() = this
            override fun getDatabasePath(name: String) = File(name)
        }
        val database = Room.databaseBuilder(context, MeelDatabase::class.java, file.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .addMigrations(*MIGRATIONS)
            .build()
        try {
            runBlocking {
                assertEquals(listOf("Home"), database.profile().zones().first().map { it.zone.name })
                val activity = database.activities().observe(ID).first()!!.activity
                assertEquals("Morning" to 1000.0, activity.title to activity.distanceM)
                assertArrayEquals(byteArrayOf(1, 2), database.activities().stream(ID)!!.points)
                assertEquals(500L, database.steps().hours(0, Long.MAX_VALUE).first().single().hour.steps)
                // Nobody from before is asked to confirm codes again.
                assertEquals(false, database.profile().get()!!.profile.hasUnconfirmedCodes)
                check(database)
            }
        } finally {
            database.close()
        }
    }

    private fun create(db: SQLiteConnection, version: Int) {
        val schema = Json.parseToJsonElement(File("schemas/${MeelDatabase::class.java.name}/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        schema.getValue("entities").jsonArray.forEach { entity ->
            val table = entity.jsonObject.text("tableName")
            db.execSQL(entity.jsonObject.text("createSql").replace("\${TABLE_NAME}", table))
            entity.jsonObject["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", table)) }
        }
        schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        db.execSQL("PRAGMA user_version = $version")
        fill(db, version)
    }

    private fun Map<String, JsonElement>.text(key: String) = getValue(key).jsonPrimitive.content

    /** Only what [version] had a place for. */
    private fun fill(db: SQLiteConnection, version: Int) {
        // Columns added without a default have to be filled along with the rest.
        var added = ""
        var values = ""
        if (version >= 2) {
            added += ", hasAutoLap, mapSource, mapLook"
            values += ", 0, 'OPEN', 'STANDARD'"
        }
        if (version >= 6) {
            added += ", hasUnconfirmedCodes"
            values += ", 0"
        }
        db.execSQL(
            "INSERT INTO profile (createdAtMillis, name, recoveryHashes, isSignedIn, isSetUp, failedLogins, lockedUntilMillis, " +
                "hasAppLock, units, stepGoal, weeklyGoalM, theme, hasVoice, hasAutoPause, keepsScreenOn$added) " +
                "VALUES (1, 'Asha', '', 1, 1, 0, 0, 0, 'METRIC', 8000, 20000, 'SYSTEM', 1, 1, 1$values)",
        )
        if (version >= 7) {
            db.execSQL("UPDATE profile SET hasAutoPause = 1")
        }
        db.execSQL("INSERT INTO privacy_zone VALUES (2, 'Home', 12.0, 77.0, 200)")
        val (entered, enteredValue) = if (version >= 7) ", hasEnteredMeasures" to ", 0" else "" to ""
        db.execSQL(
            "INSERT INTO activity (id, type, title, note, endedAtMillis, zoneId, distanceM, movingMillis, climbSource, hasRoute$entered) " +
                "VALUES ($ID, 'RUN', 'Morning', '', 9000, 'UTC', 1000, 600, 'GPS', 1$enteredValue)",
        )
        db.execSQL("INSERT INTO activity_stream VALUES ($ID, x'0102')")
        val (engine, engineValue) = if (version >= 2) ", engineVersion" to ", 2" else "" to ""
        val (auto, autoValue) = if (version >= 7) ", hasAutoPause" to ", 0" else "" to ""
        db.execSQL("INSERT INTO live_session (id, type, isFinished$engine$auto) VALUES ($ID, 'RUN', 0$engineValue$autoValue)")
        db.execSQL("INSERT INTO step_hour VALUES (3600000, 500)")
        if (version < 3) {
            db.execSQL("UPDATE live_session SET targetM = 5000")
        } else {
            db.execSQL("UPDATE live_session SET plan = '$PLAN'")
            db.execSQL("UPDATE activity SET maxHeart = 150")
            db.execSQL("INSERT INTO heart_sample VALUES ($ID, 1, 120)")
            db.execSQL("INSERT INTO saved_route VALUES ($ID, 'Loop', 1000, x'00')")
        }
        if (version >= 2) {
            db.execSQL("INSERT INTO lap VALUES ($ID, 1, 400, 400, 200)")
            // Today's total is one of those version 4 removes.
            db.execSQL("INSERT INTO step_day VALUES (${today - 1}, 7000)")
            db.execSQL("INSERT INTO step_day VALUES ($today, 7100)")
        }
    }

    private companion object {
        const val ID = 5L
        const val PLAN = """{"targetM":3000.0}"""
    }
}
