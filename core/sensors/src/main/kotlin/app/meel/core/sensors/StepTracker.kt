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
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Keeps the step history current: the live counter while Meel is open, other counters on this phone for the rest. */
class StepTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
    private val playLog: PlayStepLog,
    private val healthConnect: HealthConnect,
    private val repository: StepRepository,
) {
    /** Runs while a Meel screen is visible. */
    suspend fun track(activity: Activity) = coroutineScope {
        launch {
            playLog.subscribe(activity)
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
        repository.save(playLog.recentHours())
        repository.raise(healthConnect.days(today.minusDays(7), today))
    }

    /** All days Health Connect has. Returns how many had steps. */
    suspend fun importHistory(): Int {
        val today = LocalDate.now()
        val days = (0L..4L).flatMap { year ->
            healthConnect.days(today.minusYears(year + 1).plusDays(1), today.minusYears(year)).toList()
        }.toMap().filterValues { it > 0 }
        repository.raise(days)
        return days.size
    }
}
