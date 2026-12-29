package app.meel.core.sensors

import android.app.Activity
import android.location.Location
import app.meel.core.model.StepHour
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// What Google Play services add. A build without their libraries has neither and relies on Android alone.

/** Positions that Play services combine from GPS and the networks around. */
interface ServiceLocation {
    /** False on a phone without Play services. */
    val isAvailable: Boolean

    /** Sends positions on the main thread until the returned function is called. */
    fun request(intervalMillis: Long, onLocation: (Location) -> Unit, onFailure: (Exception) -> Unit): () -> Unit
}

/** A step log that counts while Meel is closed. */
interface StepLog {
    /** Needs a visible screen: without one Play services shows an error notification instead of finishing its setup. */
    suspend fun subscribe(activity: Activity): Boolean

    /** Steps per clock hour for the last days. Empty when the log cannot be read. */
    suspend fun recentHours(): List<StepHour>
}

@Module
@InstallIn(SingletonComponent::class)
internal interface PlayServicesOptions {
    @BindsOptionalOf
    fun serviceLocation(): ServiceLocation

    @BindsOptionalOf
    fun stepLog(): StepLog
}
