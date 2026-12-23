package app.meel.core.sensors

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Google's on-device step log. It counts while Meel is closed, needs no account and keeps 10 days. */
@SuppressLint("MissingPermission") // StepSensor.isReady checks the same permission
class PlayStepLog @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
) {
    private val isAvailable
        get() = sensor.isReady && GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
            context,
            LocalRecordingClient.LOCAL_RECORDING_CLIENT_STEPS_MIN_VERSION_CODE,
        ) == ConnectionResult.SUCCESS

    /** Needs a visible screen: without one Play services shows an error notification instead of finishing its setup. */
    suspend fun subscribe(activity: Activity): Boolean = isAvailable && try {
        FitnessLocal.getLocalRecordingClient(activity).subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).await()
        true
    } catch (e: ApiException) {
        FieldLog.add(context, "play log subscribe failed: ${e.statusCode}")
        false
    }

    /** Call after [subscribe] succeeded. Null when the log cannot be read. */
    suspend fun steps(from: Long, until: Long): Long? {
        val request = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(1, TimeUnit.DAYS)
            .setTimeRange(from, until, TimeUnit.MILLISECONDS)
            .build()
        return try {
            FitnessLocal.getLocalRecordingClient(context).readData(request).await().buckets
                .flatMap { it.dataSets }
                .flatMap { it.dataPoints }
                .sumOf { it.getValue(LocalField.FIELD_STEPS).asInt().toLong() }
        } catch (e: ApiException) {
            FieldLog.add(context, "play log read failed: ${e.statusCode}")
            null
        }
    }
}
