package app.meel.core.data

import android.content.Context
import androidx.room3.Room
import app.meel.core.security.DatabaseKey
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver
import javax.inject.Singleton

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
