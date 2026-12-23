package app.meel.core.data

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.BestEffort
import app.meel.core.model.Fix
import app.meel.core.model.PrivacyZone
import app.meel.core.model.Profile
import app.meel.core.model.RunEvent
import app.meel.core.model.StepHour
import app.meel.core.model.StepSample
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [
        ProfileEntity::class, PrivacyZoneEntity::class,
        ActivityEntity::class, ActivityStreamEntity::class, BestEffortEntity::class,
        LiveSessionEntity::class, LiveEventEntity::class, LiveFixEntity::class,
        StepSampleEntity::class, StepHourEntity::class,
    ],
    version = 1,
)
internal abstract class MeelDatabase : RoomDatabase() {
    abstract fun profile(): ProfileDao
    abstract fun activities(): ActivityDao
    abstract fun journal(): JournalDao
    abstract fun steps(): StepDao
}

@Entity(tableName = "profile", primaryKeys = ["createdAtMillis"])
internal data class ProfileEntity(@Embedded val profile: Profile)

@Entity(tableName = "privacy_zone", primaryKeys = ["id"])
internal data class PrivacyZoneEntity(@Embedded val zone: PrivacyZone)

@Entity(tableName = "activity", primaryKeys = ["id"])
internal data class ActivityEntity(@Embedded val activity: Activity)

@Entity(
    tableName = "activity_stream",
    foreignKeys = [ForeignKey(ActivityEntity::class, ["id"], ["activityId"], onDelete = ForeignKey.CASCADE)],
)
internal class ActivityStreamEntity(@PrimaryKey val activityId: Long, val points: ByteArray)

@Entity(
    tableName = "best_effort",
    primaryKeys = ["activityId", "distanceM"],
    foreignKeys = [ForeignKey(ActivityEntity::class, ["id"], ["activityId"], onDelete = ForeignKey.CASCADE)],
)
internal data class BestEffortEntity(@Embedded val effort: BestEffort)

@Entity(tableName = "live_session")
internal data class LiveSessionEntity(
    /** Start time in milliseconds. Becomes the activity id. */
    @PrimaryKey val id: Long,
    val type: ActivityType,
    val targetM: Double?,
    val isFinished: Boolean = false,
)

@Entity(
    tableName = "live_event",
    primaryKeys = ["sessionId", "atMillis"],
    foreignKeys = [ForeignKey(LiveSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
internal data class LiveEventEntity(val sessionId: Long, @Embedded val event: RunEvent)

@Entity(
    tableName = "live_fix",
    primaryKeys = ["sessionId", "atMillis"],
    foreignKeys = [ForeignKey(LiveSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
internal data class LiveFixEntity(val sessionId: Long, @Embedded val fix: Fix)

@Entity(tableName = "step_sample", primaryKeys = ["atMillis"])
internal data class StepSampleEntity(@Embedded val sample: StepSample)

@Entity(tableName = "step_hour", primaryKeys = ["startMillis"])
internal data class StepHourEntity(@Embedded val hour: StepHour)

@Dao
internal interface ProfileDao {
    @Query("SELECT * FROM profile LIMIT 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile LIMIT 1")
    suspend fun get(): ProfileEntity?

    @Upsert
    suspend fun save(profile: ProfileEntity)

    @Query("SELECT * FROM privacy_zone ORDER BY id")
    fun zones(): Flow<List<PrivacyZoneEntity>>

    @Upsert
    suspend fun save(zone: PrivacyZoneEntity)

    @Query("DELETE FROM privacy_zone WHERE id = :id")
    suspend fun deleteZone(id: Long)

    @Query("DELETE FROM profile")
    suspend fun clearProfile()

    @Query("DELETE FROM privacy_zone")
    suspend fun clearZones()
}

@Dao
internal interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY id DESC")
    fun all(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity WHERE id = :id")
    fun observe(id: Long): Flow<ActivityEntity?>

    @Query("SELECT * FROM activity_stream WHERE activityId = :id")
    suspend fun stream(id: Long): ActivityStreamEntity?

    /** SQLite returns the activity of the row that holds the minimum. */
    @Query(
        """
        SELECT e.activityId, e.distanceM, MIN(e.movingMillis) AS movingMillis
        FROM best_effort e JOIN activity a ON a.id = e.activityId
        WHERE a.type = 'RUN' GROUP BY e.distanceM ORDER BY e.distanceM
        """,
    )
    fun bests(): Flow<List<BestEffort>>

    @Upsert
    suspend fun save(activity: ActivityEntity)

    @Upsert
    suspend fun save(stream: ActivityStreamEntity)

    @Upsert
    suspend fun save(efforts: List<BestEffortEntity>)

    @Transaction
    suspend fun save(activity: ActivityEntity, stream: ActivityStreamEntity, efforts: List<BestEffortEntity>) {
        save(activity)
        save(stream)
        save(efforts)
    }

    @Query("DELETE FROM activity WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM activity")
    suspend fun clear()
}

@Dao
internal interface JournalDao {
    @Insert
    suspend fun start(session: LiveSessionEntity)

    @Query("SELECT * FROM live_session WHERE NOT isFinished ORDER BY id DESC LIMIT 1")
    suspend fun unfinished(): LiveSessionEntity?

    @Query("UPDATE live_session SET isFinished = 1 WHERE id = :id")
    suspend fun finish(id: Long)

    @Query("DELETE FROM live_session WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun append(event: LiveEventEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun append(fixes: List<LiveFixEntity>)

    @Query("SELECT * FROM live_event WHERE sessionId = :sessionId ORDER BY atMillis")
    suspend fun events(sessionId: Long): List<LiveEventEntity>

    @Query("SELECT * FROM live_fix WHERE sessionId = :sessionId ORDER BY atMillis")
    suspend fun fixes(sessionId: Long): List<LiveFixEntity>
}

@Dao
internal interface StepDao {
    @Upsert
    suspend fun save(sample: StepSampleEntity)

    /** Keeps the first and the latest reading since [since]. The ones between them add nothing to the total. */
    @Query(
        """
        DELETE FROM step_sample WHERE bootCount = :boot AND atMillis < :latest
          AND atMillis > (SELECT MIN(atMillis) FROM step_sample WHERE atMillis >= :since AND bootCount = :boot)
        """,
    )
    suspend fun thin(since: Long, latest: Long, boot: Int)

    @Transaction
    suspend fun record(sample: StepSampleEntity, since: Long) {
        save(sample)
        thin(since, sample.sample.atMillis, sample.sample.bootCount)
    }

    @Upsert
    suspend fun save(hours: List<StepHourEntity>)

    @Query("SELECT * FROM step_sample WHERE atMillis >= :from AND atMillis < :until ORDER BY atMillis")
    fun samples(from: Long, until: Long): Flow<List<StepSampleEntity>>

    @Query("SELECT * FROM step_hour WHERE startMillis >= :from AND startMillis < :until ORDER BY startMillis")
    fun hours(from: Long, until: Long): Flow<List<StepHourEntity>>

    @Query("DELETE FROM step_hour")
    suspend fun clearHours()
}
