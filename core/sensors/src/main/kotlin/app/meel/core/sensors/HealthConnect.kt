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

/** Daily steps other apps have saved in Health Connect. Once allowed, Android 14 and newer also counts there by itself. */
class HealthConnect @Inject constructor(@ApplicationContext private val context: Context) {
    val isAvailable get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun isAllowed(): Boolean = isAvailable && STEPS in client.permissionController.getGrantedPermissions()

    /** The history permission only exists on newer versions of Health Connect. Read this only when [isAvailable]. */
    val permissions: Set<String>
        get() {
            val history = client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)
            return if (history != HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) setOf(STEPS)
            else setOf(STEPS, HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
        }

    /** Without the history permission Android returns the last 30 days only. */
    suspend fun days(from: LocalDate, until: LocalDate): Map<LocalDate, Long> {
        if (!isAllowed()) return emptyMap()
        val request = AggregateGroupByPeriodRequest(
            setOf(StepsRecord.COUNT_TOTAL),
            TimeRangeFilter.between(from.atStartOfDay(), until.plusDays(1).atStartOfDay()),
            Period.ofDays(1),
        )
        return try {
            client.aggregateGroupByPeriod(request).associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0) }
        } catch (e: SecurityException) { // not allowed in the background
            unread(e)
        } catch (e: IOException) {
            unread(e)
        } catch (e: RemoteException) {
            unread(e)
        } catch (e: IllegalStateException) { // Health Connect is updating, or was asked too often
            if (e is CancellationException) throw e
            unread(e)
        }
    }

    private fun unread(e: Exception): Map<LocalDate, Long> {
        Log.w("HealthConnect", "Steps not read: ${e.javaClass.simpleName}")
        return emptyMap()
    }

    companion object {
        private val STEPS = HealthPermission.getReadPermission(StepsRecord::class)
    }
}
