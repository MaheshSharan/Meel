package app.meel.core.design

import android.Manifest
import android.os.Build
import androidx.annotation.DrawableRes

/** Every permission Meel asks for up front, with the words that explain it. Bluetooth and Health Connect are asked on their own pages. */
enum class AppPermission(val title: String, val reason: String, @DrawableRes val icon: Int, val names: List<String>) {
    LOCATION(
        "Precise location", "Distance and route while you record", R.drawable.ic_map_pin,
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
    ),
    ACTIVITY("Physical activity", "Counts your steps", R.drawable.ic_footprints, listOf(Manifest.permission.ACTIVITY_RECOGNITION)),
    NOTIFICATIONS(
        "Notifications", "Your run on the lock screen", R.drawable.ic_timer,
        if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
    ),
    ;

    companion object {
        /** Those this Android version actually asks about. */
        val asked get() = entries.filter { it.names.isNotEmpty() }
    }
}
