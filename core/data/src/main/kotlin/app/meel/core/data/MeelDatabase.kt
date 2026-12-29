package app.meel.core.data

import androidx.room3.ColumnTypeConverters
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
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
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
        StepSampleEntity::class, StepHourEntity::class, StepDayEntity::class, LapEntity::class,
        HeartSampleEntity::class, SavedRouteEntity::class, ShoeEntity::class,
    ],
    version = 10,
)
@ColumnTypeConverters(HeartZonesColumn::class)
internal abstract class MeelDatabase : RoomDatabase() {
    abstract fun profile(): ProfileDao
    abstract fun activities(): ActivityDao
    abstract fun journal(): JournalDao
    abstract fun steps(): StepDao
    abstract fun routes(): RouteDao
    abstract fun shoes(): ShoeDao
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
    /** A [app.meel.core.model.Plan] as JSON, null when nothing was planned. */
    val plan: String? = null,
    val isFinished: Boolean = false,
    /** Engine that computed the saved activity, see [app.meel.core.tracking.Analysis.VERSION]. */
    val engineVersion: Int = 0,
    /** Decided at the start and kept, so a later change of the setting does not rewrite this recording. */
    val hasAutoPause: Boolean = false,
)

/** Written during the run and kept with the activity, which has the same id. */
@Entity(tableName = "lap", primaryKeys = ["activityId", "number"])
internal data class LapEntity(val activityId: Long, @Embedded val lap: Lap)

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

@Entity(
    tableName = "heart_sample",
    primaryKeys = ["sessionId", "atMillis"],
    foreignKeys = [ForeignKey(LiveSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
internal data class HeartSampleEntity(val sessionId: Long, @Embedded val sample: HeartSample)

@Entity(tableName = "step_sample", primaryKeys = ["atMillis"])
internal data class StepSampleEntity(@Embedded val sample: StepSample)

@Entity(tableName = "step_hour", primaryKeys = ["startMillis"])
internal data class StepHourEntity(@Embedded val hour: StepHour)

/**
 * Up to 0.2.1 day totals also came from a vivo counter that could still hold an earlier day's count in the morning.
 * That spoils the day it was last read, and shows as the same total on two days in a row.
 * Google's log, the step sensor and Health Connect fill the dropped days again as far as they know them.
 */
internal const val DROP_STALE_DAYS = """
    DELETE FROM step_day WHERE epochDay = (SELECT MAX(epochDay) FROM step_day)
      OR steps = (SELECT earlier.steps FROM step_day earlier WHERE earlier.epochDay = step_day.epochDay - 1)
    """

/** Day totals from Health Connect and restored backups. */
@Entity(tableName = "step_day")
internal data class StepDayEntity(@PrimaryKey val epochDay: Long, val steps: Long)

@Dao
internal interface ProfileDao {
    @Query("SELECT * FROM profile LIMIT 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile LIMIT 1")
    suspend fun get(): ProfileEntity?

    /** Replacing does what an upsert would, as nothing refers to this row, and also works in tests off-device. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Query("SELECT * FROM activity WHERE id = :id")
    suspend fun get(id: Long): ActivityEntity?

    /** For changes that also touch the journal, so that all of them happen or none. */
    @Transaction
    suspend fun atomically(work: suspend () -> List<Long>): List<Long> = work()

    @Query("SELECT * FROM activity_stream WHERE activityId = :id")
    suspend fun stream(id: Long): ActivityStreamEntity?

    /**
     * SQLite returns the activity of the row that holds the minimum.
     * 0.2 could leave bests behind for distances a recomputed run no longer reaches, so those are skipped.
     */
    @Query(
        """
        SELECT e.activityId, e.distanceM, MIN(e.movingMillis) AS movingMillis
        FROM best_effort e JOIN activity a ON a.id = e.activityId
        WHERE a.type = 'RUN' AND a.distanceM >= e.distanceM GROUP BY e.distanceM ORDER BY e.distanceM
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
        deleteEfforts(activity.activity.id) // a recomputed run can be shorter than before
        save(efforts)
    }

    @Query("UPDATE activity SET climbM = :climbM, climbSource = 'TERRAIN' WHERE id = :id")
    suspend fun setTerrainClimb(id: Long, climbM: Double): Int

    /** Does nothing when the activity was deleted while its terrain was loading. */
    @Transaction
    suspend fun saveTerrain(stream: ActivityStreamEntity, climbM: Double) {
        if (setTerrainClimb(stream.activityId, climbM) > 0) save(stream)
    }

    @Query("DELETE FROM activity_stream WHERE activityId = :id")
    suspend fun deleteStream(id: Long)

    @Query("DELETE FROM best_effort WHERE activityId = :id")
    suspend fun deleteEfforts(id: Long)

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

    @Query("SELECT maxHeartRate FROM profile LIMIT 1")
    suspend fun maxHeartRate(): Int?

    @Query("SELECT hasAutoPause FROM live_session WHERE id = :id")
    suspend fun hasAutoPause(id: Long): Boolean?

    @Query("UPDATE live_session SET isFinished = 1, engineVersion = :engineVersion WHERE id = :id")
    suspend fun finish(id: Long, engineVersion: Int)

    @Query("SELECT * FROM live_session WHERE isFinished AND engineVersion < :engineVersion")
    suspend fun outdated(engineVersion: Int): List<LiveSessionEntity>

    @Upsert
    suspend fun save(laps: List<LapEntity>)

    @Query("SELECT * FROM lap WHERE activityId = :id ORDER BY number")
    suspend fun laps(id: Long): List<LapEntity>

    @Query("DELETE FROM lap WHERE activityId = :id")
    suspend fun deleteLaps(id: Long)

    @Query("DELETE FROM lap")
    suspend fun clearLaps()

    @Query("DELETE FROM live_session")
    suspend fun clearSessions()

    @Query("DELETE FROM live_session WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun append(event: LiveEventEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun append(fixes: List<LiveFixEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun appendHeart(samples: List<HeartSampleEntity>)

    @Query("SELECT * FROM heart_sample WHERE sessionId = :sessionId ORDER BY atMillis")
    suspend fun heart(sessionId: Long): List<HeartSampleEntity>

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

    @Query("SELECT * FROM step_day WHERE epochDay BETWEEN :from AND :until")
    fun days(from: Long, until: Long): Flow<List<StepDayEntity>>

    /** A day only ever grows. */
    @Query("INSERT INTO step_day (epochDay, steps) VALUES (:epochDay, :steps) ON CONFLICT (epochDay) DO UPDATE SET steps = MAX(steps, excluded.steps)")
    suspend fun raiseDay(epochDay: Long, steps: Long)

    @Transaction
    suspend fun raiseDays(days: Map<Long, Long>) = days.forEach { (day, steps) -> raiseDay(day, steps) }

    @Query(DROP_STALE_DAYS)
    suspend fun dropStaleDays()

    @Query("DELETE FROM step_sample")
    suspend fun clearSamples()

    @Query("DELETE FROM step_hour")
    suspend fun clearHours()

    @Query("DELETE FROM step_day")
    suspend fun clearDays()
}
