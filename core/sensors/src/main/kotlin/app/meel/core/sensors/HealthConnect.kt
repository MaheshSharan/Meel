package app.meel.core.sensors

import android.content.Context
import android.os.RemoteException
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.LocalDate
import java.time.Period
import javax.inject.Inject

enum class HealthAccess {
    ALLOWED,
    NOT_ALLOWED,

    /** Health Connect did not answer, so it is not known whether Meel may read. */
    UNREACHABLE,
}

/** Health Connect is another app and can fail on any call. [onFailure] gives the answer then. */
internal inline fun <T> askHealthConnect(onFailure: (Exception) -> T, ask: () -> T): T = try {
    ask()
} catch (e: SecurityException) { // not allowed in the background
    onFailure(e)
} catch (e: IOException) {
    onFailure(e)
} catch (e: RemoteException) {
    onFailure(e)
} catch (e: IllegalStateException) { // Health Connect is updating, or was asked too often
    if (e is CancellationException) throw e
    onFailure(e)
}

/** Daily steps other apps have saved in Health Connect. Once allowed, Android 14 and newer also counts there by itself. */
class HealthConnect @Inject constructor(@ApplicationContext private val context: Context) {
    val isAvailable get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun access(): HealthAccess {
        if (!isAvailable) return HealthAccess.NOT_ALLOWED
        return askHealthConnect({ failed(it, HealthAccess.UNREACHABLE) }) {
            if (STEPS in client.permissionController.getGrantedPermissions()) HealthAccess.ALLOWED else HealthAccess.NOT_ALLOWED
        }
    }

    /** The history permission only exists on newer versions of Health Connect. Read this only when [isAvailable]. */
    val permissions: Set<String>
        get() = askHealthConnect({ failed(it, setOf(STEPS)) }) {
            val history = client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)
            if (history != HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) setOf(STEPS)
            else setOf(STEPS, HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
        }

    /** Without the history permission Android returns the last 30 days only. Null when the days could not be read. */
    suspend fun days(from: LocalDate, until: LocalDate): Map<LocalDate, Long>? {
        when (access()) {
            HealthAccess.ALLOWED -> Unit
            HealthAccess.NOT_ALLOWED -> return emptyMap()
            HealthAccess.UNREACHABLE -> return null
        }
        val request = AggregateGroupByPeriodRequest(
            setOf(StepsRecord.COUNT_TOTAL),
            TimeRangeFilter.between(from.atStartOfDay(), until.plusDays(1).atStartOfDay()),
            Period.ofDays(1),
        )
        return askHealthConnect({ failed(it, null) }) {
            client.aggregateGroupByPeriod(request).associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0) }
        }
    }

    private fun <T> failed(e: Exception, answer: T): T {
        Log.w("HealthConnect", "Health Connect did not answer: ${e.javaClass.simpleName}")
        return answer
    }

    companion object {
        private val STEPS = HealthPermission.getReadPermission(StepsRecord::class)
    }
}
