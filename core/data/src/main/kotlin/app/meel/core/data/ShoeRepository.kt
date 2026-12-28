package app.meel.core.data

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import app.meel.core.model.Shoe
import app.meel.core.model.takeWhole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "shoe", primaryKeys = ["id"])
internal data class ShoeEntity(@Embedded val shoe: Shoe)

@Dao
internal interface ShoeDao {
    @Query("SELECT * FROM shoe ORDER BY id")
    fun all(): Flow<List<ShoeEntity>>

    @Upsert
    suspend fun save(shoe: ShoeEntity)

    @Query("UPDATE activity SET shoeId = :shoeId WHERE id = :activityId")
    suspend fun wear(activityId: Long, shoeId: Long?)

    @Query("UPDATE activity SET shoeId = NULL WHERE shoeId = :id")
    suspend fun takeOff(id: Long)

    @Query("DELETE FROM shoe WHERE id = :id")
    suspend fun remove(id: Long)

    /** No activity keeps pointing at shoes that are gone. */
    @Transaction
    suspend fun delete(id: Long) {
        takeOff(id)
        remove(id)
    }

    @Query("DELETE FROM shoe")
    suspend fun clear()
}

/** The person's shoes and which activity each was worn for. */
@Singleton
class ShoeRepository @Inject internal constructor(private val dao: ShoeDao) {
    val shoes: Flow<List<Shoe>> = dao.all().map { rows -> rows.map { it.shoe } }

    suspend fun add(name: String) = dao.save(ShoeEntity(Shoe(System.currentTimeMillis(), name.trim().takeWhole(Shoe.MOST_NAME))))

    suspend fun delete(id: Long) = dao.delete(id)

    /** Null takes the shoes off the activity. */
    suspend fun wear(activityId: Long, shoeId: Long?) = dao.wear(activityId, shoeId)
}
