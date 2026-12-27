package app.meel.feature.account

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.meel.core.design.AppPermission
import app.meel.core.design.ListRow
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SectionTitle
import app.meel.core.design.openAppSettings
import app.meel.core.design.rememberPermission

/** Everything Meel may access, and the way to change it. */
@Composable
internal fun PermissionsPage(model: AccountViewModel, onBack: () -> Unit, onOpen: (AccountPage) -> Unit) {
    val context = LocalContext.current
    Page("Permissions", onBack = onBack) {
        AppPermission.asked.forEach { PermissionRow(it, rememberPermission(it.names)) }
        LiveCardRow()
        SectionTitle("Optional")
        ListRow("Step history", subtitle = "Health Connect", icon = R.drawable.ic_heartbeat, onClick = { onOpen(AccountPage.STEPS) })
        ListRow("Heart rate sensor", subtitle = "Bluetooth, only after you pick one", icon = R.drawable.ic_heart, onClick = { onOpen(AccountPage.HEART) })
        BatteryRow()
        ListRow("Android app settings", subtitle = "Turn a permission off", icon = R.drawable.ic_gear, onClick = context::openAppSettings)
    }
}

/** Android 16 and newer let the person turn live updates off apart from notifications. */
@Composable
private fun LiveCardRow() {
    if (Build.VERSION.SDK_INT < 36) return
    val context = LocalContext.current
    var isOff by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val manager = NotificationManagerCompat.from(context)
        isOff = manager.areNotificationsEnabled() && !manager.canPostPromotedNotifications()
        onPauseOrDispose { }
    }
    if (!isOff) return
    AllowRow("Live lock screen card", "Live updates are off for Meel", R.drawable.ic_timer, isAllowed = false, action = "Turn on") {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
}
