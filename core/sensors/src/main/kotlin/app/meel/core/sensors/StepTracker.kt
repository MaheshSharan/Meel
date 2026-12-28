package app.meel.core.sensors

import android.app.Activity
import android.content.Context
import android.provider.Settings
import app.meel.core.data.StepRepository
import app.meel.core.model.StepSample
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Keeps the step history current: the live counter while Meel is open, other counters on this phone for the rest. */
class StepTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
    stepLog: Optional<StepLog>,
    private val healthConnect: HealthConnect,
    private val repository: StepRepository,
) {
    private val stepLog = stepLog.getOrNull()

    /** Runs while a Meel screen is visible. */
    suspend fun track(activity: Activity) = coroutineScope {
        launch {
            stepLog?.subscribe(activity)
            while (true) {
                sync()
                delay(1.minutes)
            }
        }
        launch {
            sensor.counter.collect {
                record(it)
                delay(2.seconds)
            }
        }
    }

    suspend fun record(counter: Long) {
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        repository.record(StepSample(System.currentTimeMillis(), boot, counter))
    }

    /** Everything that can be read without the sensor, so the widget can call it too. */
    suspend fun sync() {
        val today = LocalDate.now()
        stepLog?.let { repository.save(it.recentHours()) }
        healthConnect.days(today.minusDays(7), today)?.let { repository.raise(it) }
    }

    /** All days Health Connect has. Returns how many had steps, or null when not all of them could be read. */
    suspend fun importHistory(): Int? {
        val today = LocalDate.now()
        val history = historyOf(
            (0L..4L).map { year -> healthConnect.days(today.minusYears(year + 1).plusDays(1), today.minusYears(year)) },
        )
        repository.raise(history.days)
        return history.days.size.takeIf { history.isComplete }
    }
}

internal data class StepHistory(val days: Map<LocalDate, Long>, val isComplete: Boolean)

/** The days with steps out of the [parts] that were read. A part that was not read is null. */
internal fun historyOf(parts: List<Map<LocalDate, Long>?>): StepHistory {
    val days = parts.filterNotNull().flatMap { it.toList() }.toMap().filterValues { it > 0 }
    return StepHistory(days, isComplete = null !in parts)
}
