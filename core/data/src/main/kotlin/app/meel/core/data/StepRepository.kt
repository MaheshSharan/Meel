package app.meel.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import app.meel.core.model.StepSample
import app.meel.core.tracking.StepLedger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "step_sample")
internal data class StepSampleEntity(
    @PrimaryKey val atMillis: Long,
    val sinceBootMillis: Long,
    val bootCount: Int,
    val counter: Long,
    val zoneId: String,
)

@Dao
internal interface StepDao {
    @Insert(onConflict = androidx.room3.OnConflictStrategy.REPLACE)
    suspend fun insert(sample: StepSampleEntity)

    @Query("SELECT * FROM step_sample ORDER BY atMillis DESC LIMIT 1")
    suspend fun latest(): StepSampleEntity?

    /** Samples in the range plus the nearest one on each side, so the edges can be interpolated. */
    @Query(
        """
        SELECT * FROM step_sample
        WHERE atMillis >= COALESCE((SELECT MAX(atMillis) FROM step_sample WHERE atMillis <= :from), :from)
          AND atMillis <= COALESCE((SELECT MIN(atMillis) FROM step_sample WHERE atMillis >= :until), :until)
        ORDER BY atMillis
        """,
    )
    fun around(from: Long, until: Long): Flow<List<StepSampleEntity>>
}

@Singleton
class StepRepository @Inject internal constructor(private val dao: StepDao) {

    suspend fun record(sample: StepSample) = dao.insert(
        StepSampleEntity(sample.atMillis, sample.sinceBootMillis, sample.bootCount, sample.counter, sample.zoneId),
    )

    suspend fun latest(): StepSample? = dao.latest()?.toModel()

    fun samples(from: Long, until: Long): Flow<List<StepSample>> =
        dao.around(from, until).map { rows -> rows.map { it.toModel() } }

    fun steps(from: Long, until: Long): Flow<Long> =
        samples(from, until).map { StepLedger.stepsBetween(it, from, until) }
}

private fun StepSampleEntity.toModel() = StepSample(atMillis, sinceBootMillis, bootCount, counter, zoneId)
