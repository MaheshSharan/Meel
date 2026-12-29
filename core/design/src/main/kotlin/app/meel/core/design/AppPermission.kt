package app.meel.core.design

import android.Manifest
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Every permission Meel asks for up front, with the words that explain it. Bluetooth and Health Connect are asked on their own pages. */
enum class AppPermission(
    @StringRes private val titleRes: Int,
    @StringRes private val reasonRes: Int,
    @DrawableRes val icon: Int,
    val names: List<String>,
) {
    LOCATION(
        R.string.design_location, R.string.design_location_reason, R.drawable.ic_map_pin,
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
    ),
    ACTIVITY(R.string.design_activity, R.string.design_activity_reason, R.drawable.ic_footprints, listOf(Manifest.permission.ACTIVITY_RECOGNITION)),
    NOTIFICATIONS(
        R.string.design_notifications, R.string.design_notifications_reason, R.drawable.ic_timer,
        if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
    ),
    ;

    val title: String @Composable get() = stringResource(titleRes)
    val reason: String @Composable get() = stringResource(reasonRes)

    companion object {
        /** Those this Android version actually asks about. */
        val asked get() = entries.filter { it.names.isNotEmpty() }
    }
}
