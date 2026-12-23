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

@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, databaseKey: DatabaseKey): MeelDatabase {
        System.loadLibrary("sqlcipher")
        val file = context.getDatabasePath("meel.db")
        val key = databaseKey.loadOrCreate(databaseExists = file.exists())
        return Room.databaseBuilder(context, MeelDatabase::class.java, file.absolutePath)
            .setDriver(SQLCipherDriver(rawKey(key), null, null))
            .addMigrations(LapsMapsAndStepDays)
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

    /** SQLCipher's x'hex' form uses the key as is. The key is already random, so slow key stretching adds nothing. */
    @OptIn(ExperimentalStdlibApi::class)
    private fun rawKey(key: ByteArray) = "x'${key.toHexString()}'".toByteArray()
}
