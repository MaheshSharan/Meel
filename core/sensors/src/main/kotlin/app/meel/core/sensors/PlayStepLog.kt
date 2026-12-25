package app.meel.core.sensors

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.Log
import app.meel.core.model.StepHour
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import javax.inject.Inject

private const val TAG = "PlayStepLog"
private const val KEPT_DAYS = 9L

/** Google's on-device step log. It counts while Meel is closed, needs no account and keeps 10 days. */
@SuppressLint("MissingPermission") // StepSensor.isAllowed checks the same permission
class PlayStepLog @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sensor: StepSensor,
) {
    private val isAvailable
        get() = sensor.isAllowed && GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
            context,
            LocalRecordingClient.LOCAL_RECORDING_CLIENT_STEPS_MIN_VERSION_CODE,
        ) == ConnectionResult.SUCCESS

    /** Needs a visible screen: without one Play services shows an error notification instead of finishing its setup. */
    suspend fun subscribe(activity: Activity): Boolean = isAvailable && try {
        FitnessLocal.getLocalRecordingClient(activity).subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).await()
        true
    } catch (e: ApiException) {
        Log.w(TAG, "Subscribing failed with status ${e.statusCode}")
        false
    }

    /** Steps per clock hour for the last days. Empty when the log cannot be read. */
    suspend fun recentHours(): List<StepHour> {
        if (!isAvailable) return emptyList()
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val request = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(1, TimeUnit.HOURS)
            .setTimeRange(
                now.minusDays(KEPT_DAYS).truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli(),
                now.toInstant().toEpochMilli(),
                TimeUnit.MILLISECONDS,
            )
            .build()
        return try {
            FitnessLocal.getLocalRecordingClient(context).readData(request).await().buckets.map { bucket ->
                val steps = bucket.dataSets.flatMap { it.dataPoints }.sumOf { it.getValue(LocalField.FIELD_STEPS).asInt().toLong() }
                StepHour(bucket.getStartTime(TimeUnit.MILLISECONDS), steps)
            }.filter { it.steps > 0 }
        } catch (e: ApiException) {
            Log.w(TAG, "Reading failed with status ${e.statusCode}")
            emptyList()
        }
    }
}
