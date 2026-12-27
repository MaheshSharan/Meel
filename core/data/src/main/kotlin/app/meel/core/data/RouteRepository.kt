package app.meel.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import app.meel.core.model.Position
import app.meel.core.model.SavedRoute
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Geo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Entity(tableName = "saved_route")
internal class SavedRouteEntity(@PrimaryKey val id: Long, val name: String, val distanceM: Double, val points: ByteArray)

@Dao
internal interface RouteDao {
    @Query("SELECT * FROM saved_route ORDER BY id DESC")
    fun all(): Flow<List<SavedRouteEntity>>

    @Query("SELECT id FROM saved_route ORDER BY id DESC")
    suspend fun ids(): List<Long>

    @Query("SELECT * FROM saved_route WHERE id = :id")
    suspend fun get(id: Long): SavedRouteEntity?

    @Upsert
    suspend fun save(route: SavedRouteEntity)

    @Query("DELETE FROM saved_route WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM saved_route")
    suspend fun clear()
}

/** Routes kept to go again. */
@Singleton
class RouteRepository @Inject internal constructor(private val dao: RouteDao) {
    val routes: Flow<List<SavedRoute>> = dao.all().map { rows -> rows.map { SavedRoute(it.id, it.name, it.distanceM) } }

    suspend fun way(id: Long): List<Position> = dao.get(id)?.points?.unpackWay().orEmpty()

    /** Keeps the way of an activity under the same [id], so saving it twice changes nothing. */
    suspend fun save(id: Long, name: String, points: List<TrackPoint>) {
        require(points.size > 1) { "No way to keep" }
        dao.save(SavedRouteEntity(id, name, points.last().distanceM, points.thinned().packWay()))
    }

    suspend fun delete(id: Long) = dao.delete(id)
}

private const val LEAST_STEP_M = 5.0
private const val DEGREE_SCALE = 1e7

/** Closer points say nothing new about the way and make drawing and following it slower. */
internal fun List<TrackPoint>.thinned(leastM: Double = LEAST_STEP_M): List<Position> {
    val kept = mutableListOf<Position>()
    for (point in this) {
        val last = kept.lastOrNull()
        if (last == null || point === last() || Geo.distance(last.latitude, last.longitude, point.latitude, point.longitude) >= leastM) {
            kept += Position(point.latitude, point.longitude)
        }
    }
    return kept
}

internal fun List<Position>.packWay(): ByteArray {
    val buffer = ByteBuffer.allocate(size * 8)
    forEach { buffer.putInt((it.latitude * DEGREE_SCALE).roundToInt()).putInt((it.longitude * DEGREE_SCALE).roundToInt()) }
    return buffer.array()
}

internal fun ByteArray.unpackWay(): List<Position> {
    val buffer = ByteBuffer.wrap(this)
    return List(size / 8) { Position(buffer.getInt() / DEGREE_SCALE, buffer.getInt() / DEGREE_SCALE) }
}
