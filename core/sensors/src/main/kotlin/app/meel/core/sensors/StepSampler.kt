package app.meel.core.sensors

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import app.meel.core.data.StepRepository
import app.meel.core.model.StepSample
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject

/**
 * Copies the step counter into the ledger while Meel is open or recording.
 * Android hides the counter from closed apps, jobs and boot receivers included. [PlayStepLog] covers those hours.
 */
class StepSampler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
    private val repository: StepRepository,
) {
    /** Null when the counter cannot be read. */
    suspend fun sample(): StepSample? = sensor.read()?.let { record(it) }

    suspend fun record(counter: Long): StepSample {
        val sample = StepSample(
            atMillis = System.currentTimeMillis(),
            sinceBootMillis = SystemClock.elapsedRealtime(),
            bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
            counter = counter,
            zoneId = ZoneId.systemDefault().id,
        )
        repository.record(sample)
        return sample
    }
}
