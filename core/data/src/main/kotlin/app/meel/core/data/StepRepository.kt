package app.meel.core.data

import app.meel.core.model.StepHour
import app.meel.core.model.StepSample
import app.meel.core.tracking.StepLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Every time zone starts its day on a multiple of 15 minutes, so no window spans midnight. */
private const val WINDOW_MILLIS = 15 * 60_000L

/** The current date, again after midnight. */
fun today(): Flow<LocalDate> = flow {
    while (true) {
        emit(LocalDate.now())
        delay(30.seconds)
    }
}.distinctUntilChanged()

@Singleton
class StepRepository @Inject internal constructor(private val dao: StepDao) {

    suspend fun record(sample: StepSample) = dao.record(StepSampleEntity(sample), since = sample.atMillis - sample.atMillis % WINDOW_MILLIS)

    suspend fun save(hours: List<StepHour>) = dao.save(hours.map { StepHourEntity(it) })

    /** Day totals from another counter on this phone. */
    suspend fun raise(days: Map<LocalDate, Long>) = dao.raiseDays(days.filterValues { it > 0 }.mapKeys { it.key.toEpochDay() })

    /**
     * Steps per day. Every source can only miss steps, never invent them: Google's log can lag,
     * the counter is blind while Meel is closed, others may start late. So the highest number is the closest one.
     */
    fun days(from: LocalDate, until: LocalDate): Flow<Map<LocalDate, Long>> {
        val start = from.startMillis()
        val end = until.plusDays(1).startMillis()
        return combine(dao.hours(start, end), dao.samples(start, end), dao.days(from.toEpochDay(), until.toEpochDay())) { hours, samples, others ->
            val logged = hours.groupBy { it.hour.startMillis.toDate() }.mapValues { (_, day) -> day.sumOf { it.hour.steps } }
            val counted = samples.map { it.sample }.groupBy { it.atMillis.toDate() }
                .mapValues { (_, day) -> StepLedger.stepsWithin(day, 0, Long.MAX_VALUE) }
            val other = others.associate { LocalDate.ofEpochDay(it.epochDay) to it.steps }
            (logged.keys + counted.keys + other.keys).associateWith { maxOf(logged[it] ?: 0, counted[it] ?: 0, other[it] ?: 0) }
        }.flowOn(Dispatchers.Default)
    }

    /** Steps for each hour of a day, 24 numbers. Days without any are missing. */
    fun hours(from: LocalDate, until: LocalDate): Flow<Map<LocalDate, List<Long>>> =
        dao.hours(from.startMillis(), until.plusDays(1).startMillis()).map { rows ->
            val zone = ZoneId.systemDefault()
            rows.groupBy { it.hour.startMillis.toDate() }.mapValues { (_, day) ->
                val byHour = day.groupBy { Instant.ofEpochMilli(it.hour.startMillis).atZone(zone).hour }
                List(24) { hour -> byHour[hour].orEmpty().sumOf { it.hour.steps } }
            }
        }.flowOn(Dispatchers.Default)

    private fun LocalDate.startMillis() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun Long.toDate() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
}
