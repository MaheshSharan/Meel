package app.meel.core.data

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(entities = [StepSampleEntity::class, LiveSessionEntity::class, LiveFixEntity::class], version = 1)
internal abstract class MeelDatabase : RoomDatabase() {
    abstract fun steps(): StepDao
    abstract fun journal(): JournalDao
}
