package app.meel.core.playservices

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import app.meel.core.sensors.ServiceLocation
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The fused location of Google Play services. */
@SuppressLint("MissingPermission") // the recording service starts only after precise location is granted
internal class PlayLocation @Inject constructor(@ApplicationContext private val context: Context) : ServiceLocation {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override val isAvailable
        get() = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    override fun request(intervalMillis: Long, onLocation: (Location) -> Unit, onFailure: (Exception) -> Unit): () -> Unit {
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) = result.locations.forEach(onLocation)
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
            .setMinUpdateIntervalMillis(intervalMillis)
            .build()
        client.requestLocationUpdates(request, callback, Looper.getMainLooper()).addOnFailureListener(onFailure)
        return { client.removeLocationUpdates(callback) }
    }
}
