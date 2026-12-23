package app.meel.core.data

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import app.meel.core.model.Fix
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "live_session")
internal data class LiveSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
)

@Entity(
    tableName = "live_fix",
    primaryKeys = ["sessionId", "elapsedNanos"],
    foreignKeys = [
        ForeignKey(
            entity = LiveSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class LiveFixEntity(val sessionId: Long, @Embedded val fix: StoredFix)

internal data class StoredFix(
    val atMillis: Long,
    val elapsedNanos: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val altitudeM: Double?,
    val altitudeAccuracyM: Float?,
    val mslAltitudeM: Double?,
    val speedMps: Float?,
    val speedAccuracyMps: Float?,
    val bearingDeg: Float?,
    val stepCounter: Long?,
)

@Dao
internal interface JournalDao {
    @Insert
    suspend fun start(session: LiveSessionEntity): Long

    @Query("UPDATE live_session SET endedAtMillis = :atMillis WHERE id = :sessionId")
    suspend fun finish(sessionId: Long, atMillis: Long)

    @Query("SELECT id FROM live_session WHERE endedAtMillis IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun unfinished(): Long?

    @Query("SELECT * FROM live_session ORDER BY id DESC")
    fun sessions(): Flow<List<LiveSessionEntity>>

    @Insert(onConflict = androidx.room3.OnConflictStrategy.IGNORE)
    suspend fun append(fixes: List<LiveFixEntity>)

    @Query("SELECT * FROM live_fix WHERE sessionId = :sessionId ORDER BY elapsedNanos")
    suspend fun fixes(sessionId: Long): List<LiveFixEntity>
}

data class JournalSession(val id: Long, val startedAtMillis: Long, val endedAtMillis: Long?)

/** Crash-safe log of a run in progress. */
@Singleton
class RunJournal @Inject internal constructor(private val dao: JournalDao) {
    val sessions: Flow<List<JournalSession>> =
        dao.sessions().map { rows -> rows.map { JournalSession(it.id, it.startedAtMillis, it.endedAtMillis) } }

    suspend fun start(atMillis: Long): Long = dao.start(LiveSessionEntity(startedAtMillis = atMillis))

    suspend fun finish(sessionId: Long, atMillis: Long) = dao.finish(sessionId, atMillis)

    suspend fun unfinished(): Long? = dao.unfinished()

    suspend fun append(sessionId: Long, fixes: List<Fix>) =
        dao.append(fixes.map { LiveFixEntity(sessionId, it.toStored()) })

    suspend fun fixes(sessionId: Long): List<Fix> = dao.fixes(sessionId).map { it.fix.toModel() }
}

private fun Fix.toStored() = StoredFix(
    atMillis, elapsedNanos, latitude, longitude, accuracyM, altitudeM, altitudeAccuracyM,
    mslAltitudeM, speedMps, speedAccuracyMps, bearingDeg, stepCounter,
)

private fun StoredFix.toModel() = Fix(
    atMillis, elapsedNanos, latitude, longitude, accuracyM, altitudeM, altitudeAccuracyM,
    mslAltitudeM, speedMps, speedAccuracyMps, bearingDeg, stepCounter,
)
