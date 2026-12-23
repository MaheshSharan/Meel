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
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Keeps the step history current: the live counter while Meel is open, Google's log for the rest. */
class StepTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
    private val playLog: PlayStepLog,
    private val repository: StepRepository,
) {
    /** Runs while a Meel screen is visible. */
    suspend fun track(activity: Activity) {
        if (!sensor.isAllowed) return
        coroutineScope {
            launch {
                if (playLog.subscribe(activity)) {
                    while (true) {
                        syncLog()
                        delay(1.minutes)
                    }
                }
            }
            launch {
                sensor.counter.collect {
                    record(it)
                    delay(2.seconds)
                }
            }
        }
    }

    suspend fun record(counter: Long) {
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        repository.record(StepSample(System.currentTimeMillis(), boot, counter))
    }

    suspend fun syncLog() {
        repository.save(playLog.recentHours())
    }
}
