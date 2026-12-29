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
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.meel.core.design.AppPermission
import app.meel.core.design.ListRow
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SectionTitle
import app.meel.core.design.openAppSettings
import app.meel.core.design.rememberPermission
import app.meel.feature.account.R as AccountR

/** Everything Meel may access, and the way to change it. */
@Composable
internal fun PermissionsPage(model: AccountViewModel, onBack: () -> Unit, onOpen: (AccountPage) -> Unit) {
    val context = LocalContext.current
    Page(stringResource(AccountR.string.account_permissions), onBack = onBack) {
        AppPermission.asked.forEach { PermissionRow(it, rememberPermission(it.names)) }
        LiveCardRow()
        SectionTitle(stringResource(AccountR.string.account_optional))
        ListRow(stringResource(AccountR.string.account_step_history), subtitle = stringResource(AccountR.string.account_health_connect), icon = R.drawable.ic_heartbeat, onClick = { onOpen(AccountPage.STEPS) })
        ListRow(stringResource(AccountR.string.account_heart_sensor), subtitle = stringResource(AccountR.string.account_bluetooth_after), icon = R.drawable.ic_heart, onClick = { onOpen(AccountPage.HEART) })
        BatteryRow()
        ListRow(stringResource(AccountR.string.account_android_settings), subtitle = stringResource(AccountR.string.account_turn_off_permission), icon = R.drawable.ic_gear, onClick = context::openAppSettings)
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
    AllowRow(
        stringResource(AccountR.string.account_live_card), stringResource(AccountR.string.account_live_card_off), R.drawable.ic_timer, isAllowed = false, action = stringResource(AccountR.string.account_turn_on),
    ) {
        context.openScreen(
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
}
