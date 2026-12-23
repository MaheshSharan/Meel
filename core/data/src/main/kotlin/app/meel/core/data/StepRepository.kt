package app.meel.core.data

import app.meel.core.model.StepHour
import app.meel.core.model.StepSample
import app.meel.core.tracking.StepLedger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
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

    /**
     * Steps per day. Both sources can only miss steps, never invent them: Google's log can lag,
     * and the counter is blind while Meel is closed. So the higher number is the closer one.
     */
    fun days(from: LocalDate, until: LocalDate): Flow<Map<LocalDate, Long>> {
        val start = from.startMillis()
        val end = until.plusDays(1).startMillis()
        return combine(dao.hours(start, end), dao.samples(start, end)) { hours, samples ->
            val logged = hours.groupBy { it.hour.startMillis.toDate() }.mapValues { (_, day) -> day.sumOf { it.hour.steps } }
            val counted = samples.map { it.sample }.groupBy { it.atMillis.toDate() }
                .mapValues { (_, day) -> StepLedger.stepsWithin(day, 0, Long.MAX_VALUE) }
            (logged.keys + counted.keys).associateWith { maxOf(logged[it] ?: 0, counted[it] ?: 0) }
        }
    }

    /** Steps for each hour of [date], 24 numbers. */
    fun hours(date: LocalDate): Flow<List<Long>> =
        dao.hours(date.startMillis(), date.plusDays(1).startMillis()).map { rows ->
            val zone = ZoneId.systemDefault()
            val byHour = rows.groupBy { Instant.ofEpochMilli(it.hour.startMillis).atZone(zone).hour }
            List(24) { hour -> byHour[hour].orEmpty().sumOf { it.hour.steps } }
        }

    private fun LocalDate.startMillis() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun Long.toDate() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
}
