package app.meel.core.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.location.LocationListenerCompat
import app.meel.core.model.Fix
import app.meel.core.tracking.RunClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

private const val TAG = "LocationSource"
private const val INTERVAL_MILLIS = 1_000L
private const val RESTING_INTERVAL_MILLIS = 30_000L

/** A pause this long is a rest or was forgotten. */
private const val LONG_PAUSE_MILLIS = 5 * 60_000L
private const val GPS_EXPIRES_MILLIS = 10_000L

/** How long a position taken at [fixElapsedNanos] still tells of the signal. Zero or less once it no longer does. */
fun gpsExpiresIn(fixElapsedNanos: Long, nowElapsedMillis: Long): Long = fixElapsedNanos / 1_000_000 + GPS_EXPIRES_MILLIS - nowElapsedMillis

/** How often a recording asks for a position, after [pausedForMillis] of a pause by hand. Null while it is not paused. */
internal fun recordingInterval(pausedForMillis: Long?): Long =
    if (pausedForMillis != null && pausedForMillis >= LONG_PAUSE_MILLIS) RESTING_INTERVAL_MILLIS else INTERVAL_MILLIS

/** Precise positions, one per second unless asked for fewer, from Google Play services or, without them, straight from the GPS chip. */
@SuppressLint("MissingPermission") // the recording service starts only after precise location is granted
class LocationSource @Inject constructor(@ApplicationContext private val context: Context, service: Optional<ServiceLocation>) {
    private val service = service.getOrNull()
    private val manager = context.getSystemService(LocationManager::class.java)

    val positions: Flow<Location> get() = positions(INTERVAL_MILLIS)

    fun positions(intervalMillis: Long): Flow<Location> = callbackFlow {
        val listener = LocationListenerCompat { trySend(it) }
        val stopService = service?.takeIf { it.isAvailable }?.request(intervalMillis, { trySend(it) }) {
            Log.w(TAG, "Play services gave no location, using GPS directly", it)
            // It can fail after the last listener has gone. Starting GPS then would never be stopped.
            if (!isClosedForSend) listen(listener, intervalMillis)
        }
        if (stopService == null) listen(listener, intervalMillis)
        awaitClose {
            stopService?.invoke()
            manager.removeUpdates(listener)
        }
    }.buffer(Channel.UNLIMITED)

    private fun listen(listener: LocationListenerCompat, intervalMillis: Long) {
        if (LocationManager.GPS_PROVIDER in manager.allProviders) {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, intervalMillis, 0f, listener, Looper.getMainLooper())
        } else {
            Log.w(TAG, "This phone has no GPS")
        }
    }
}

internal fun Location.toFix(clock: RunClock, stepCounter: Long?) = Fix(
    // Satellite time and phone time can differ, so the fix is placed by its time since boot.
    atMillis = clock.at(elapsedRealtimeNanos / 1_000_000),
    elapsedNanos = elapsedRealtimeNanos,
    latitude = latitude,
    longitude = longitude,
    accuracyM = accuracy,
    altitudeM = altitude.takeIf { hasAltitude() },
    altitudeAccuracyM = verticalAccuracyMeters.takeIf { hasVerticalAccuracy() },
    mslAltitudeM = if (Build.VERSION.SDK_INT >= 34 && hasMslAltitude()) mslAltitudeMeters else null,
    speedMps = speed.takeIf { hasSpeed() },
    speedAccuracyMps = speedAccuracyMetersPerSecond.takeIf { hasSpeedAccuracy() },
    // Some providers send exactly 0 when they do not know the heading.
    bearingDeg = bearing.takeIf { hasBearing() && it != 0f },
    stepCounter = stepCounter,
)
