package app.meel.core.data

import android.content.Context
import androidx.room3.Room
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import app.meel.core.security.DatabaseKey
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver
import javax.inject.Singleton

/** 0.1 to 0.2. Auto-pause also goes off for everyone, because a stopwatch must not stop by itself. */
private object LapsMapsAndStepDays : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE profile ADD COLUMN hasAutoLap INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profile ADD COLUMN mapSource TEXT NOT NULL DEFAULT 'OPEN'",
            "ALTER TABLE profile ADD COLUMN mapLook TEXT NOT NULL DEFAULT 'STANDARD'",
            "ALTER TABLE profile ADD COLUMN googleMapsKey TEXT",
            "UPDATE profile SET hasAutoPause = 0",
            "ALTER TABLE live_session ADD COLUMN engineVersion INTEGER NOT NULL DEFAULT 0",
            "CREATE TABLE IF NOT EXISTS lap (activityId INTEGER NOT NULL, number INTEGER NOT NULL, totalMillis INTEGER NOT NULL, " +
                "lapMillis INTEGER NOT NULL, distanceM REAL NOT NULL, PRIMARY KEY(activityId, number))",
            "CREATE TABLE IF NOT EXISTS step_day (epochDay INTEGER NOT NULL, steps INTEGER NOT NULL, PRIMARY KEY(epochDay))",
        ).forEach { connection.execSQL(it) }
    }
}

/** 0.2.1 to 0.2.2. The target distance moves into the plan, which also holds a target time, intervals and a route. */
private object PlansRoutesAndHeart : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE profile ADD COLUMN heartSensor TEXT",
            "ALTER TABLE profile ADD COLUMN heartSensorName TEXT",
            "ALTER TABLE activity ADD COLUMN averageHeart INTEGER",
            "ALTER TABLE activity ADD COLUMN maxHeart INTEGER",
            "ALTER TABLE live_session ADD COLUMN plan TEXT",
            "UPDATE live_session SET plan = '{\"targetM\":' || targetM || '}' WHERE targetM IS NOT NULL",
            "ALTER TABLE live_session DROP COLUMN targetM",
            "CREATE TABLE IF NOT EXISTS heart_sample (sessionId INTEGER NOT NULL, atMillis INTEGER NOT NULL, bpm INTEGER NOT NULL, " +
                "PRIMARY KEY(sessionId, atMillis), FOREIGN KEY(sessionId) REFERENCES live_session(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            "CREATE TABLE IF NOT EXISTS saved_route (id INTEGER NOT NULL, name TEXT NOT NULL, distanceM REAL NOT NULL, points BLOB NOT NULL, PRIMARY KEY(id))",
        ).forEach { connection.execSQL(it) }
    }
}

/** Removes wrong day totals, see [DROP_STALE_DAYS]. The tables stay the same. */
internal object StaleStepDays : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(DROP_STALE_DAYS)
    }
}

private object SharpSatelliteKey : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE profile ADD COLUMN esriKey TEXT")
    }
}

private object UnconfirmedCodes : Migration(5, 6) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE profile ADD COLUMN hasUnconfirmedCodes INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * Marks what computing a recording again must keep. What was chosen before is not known, so it is read off what is:
 * a distance without a route was typed in, the first engine always paused by itself, and later ones followed the
 * setting, except between intervals.
 */
private object EnteredMeasuresAndAutoPause : Migration(6, 7) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE activity ADD COLUMN hasEnteredMeasures INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE live_session ADD COLUMN hasAutoPause INTEGER NOT NULL DEFAULT 0",
            "UPDATE activity SET hasEnteredMeasures = 1 WHERE hasRoute = 0 AND distanceM > 0 AND id IN (SELECT id FROM live_session)",
            "UPDATE live_session SET hasAutoPause = CASE WHEN isFinished AND engineVersion = 0 THEN 1 " +
                "WHEN plan LIKE '%\"intervals\":{%' THEN 0 ELSE COALESCE((SELECT hasAutoPause FROM profile LIMIT 1), 0) END",
        ).forEach { connection.execSQL(it) }
    }
}

private object HeartZonesColumns : Migration(7, 8) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE profile ADD COLUMN maxHeartRate INTEGER")
        connection.execSQL("ALTER TABLE activity ADD COLUMN heartZones TEXT")
    }
}

private object Shoes : Migration(8, 9) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE activity ADD COLUMN shoeId INTEGER")
        connection.execSQL("CREATE TABLE IF NOT EXISTS shoe (id INTEGER NOT NULL, name TEXT NOT NULL, PRIMARY KEY(id))")
    }
}

private object Avatars : Migration(9, 10) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE profile ADD COLUMN avatar INTEGER NOT NULL DEFAULT 0")
    }
}

/** Every step from the first version to the current one. */
internal val MIGRATIONS = arrayOf(
    LapsMapsAndStepDays, PlansRoutesAndHeart, StaleStepDays, SharpSatelliteKey, UnconfirmedCodes, EnteredMeasuresAndAutoPause, HeartZonesColumns, Shoes, Avatars,
)

@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, databaseKey: DatabaseKey): MeelDatabase {
        System.loadLibrary("sqlcipher")
        val file = context.getDatabasePath(DATABASE_NAME)
        val key = databaseKey.loadOrCreate(databaseExists = file.exists())
        return Room.databaseBuilder(context, MeelDatabase::class.java, file.absolutePath)
            .setDriver(SQLCipherDriver(rawKey(key), null, null))
            .addMigrations(*MIGRATIONS)
            .build()
    }

    @Provides
    fun profile(database: MeelDatabase): ProfileDao = database.profile()

    @Provides
    fun activities(database: MeelDatabase): ActivityDao = database.activities()

    @Provides
    fun journal(database: MeelDatabase): JournalDao = database.journal()

    @Provides
    fun steps(database: MeelDatabase): StepDao = database.steps()

    @Provides
    fun routes(database: MeelDatabase): RouteDao = database.routes()

    @Provides
    fun shoes(database: MeelDatabase): ShoeDao = database.shoes()

    /** SQLCipher's x'hex' form uses the key as is. The key is already random, so slow key stretching adds nothing. */
    @OptIn(ExperimentalStdlibApi::class)
    private fun rawKey(key: ByteArray) = "x'${key.toHexString()}'".toByteArray()
}
