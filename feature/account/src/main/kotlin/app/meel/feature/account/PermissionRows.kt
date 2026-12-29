package app.meel.feature.account

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.AppPermission
import app.meel.core.design.ListRow
import app.meel.core.design.PermissionState
import app.meel.core.design.R
import app.meel.core.design.has
import app.meel.feature.account.R as AccountR

@Composable
internal fun PermissionRow(permission: AppPermission, state: PermissionState) {
    val context = LocalContext.current
    // Android lets the person share a rough position only, which cannot measure a route.
    val isRough = permission == AppPermission.LOCATION && !state.isGranted && context.has(Manifest.permission.ACCESS_COARSE_LOCATION)
    val text = if (isRough) stringResource(AccountR.string.account_switch_precise) else permission.reason
    AllowRow(permission.title, text, permission.icon, state.isGranted, onAllow = state::ask)
}

@Composable
internal fun AllowRow(title: String, text: String, icon: Int, isAllowed: Boolean, action: String = stringResource(AccountR.string.account_allow), onAllow: () -> Unit) =
    ListRow(title, subtitle = text, icon = icon) {
        if (isAllowed) {
            Icon(painterResource(R.drawable.ic_check), stringResource(AccountR.string.account_allowed, title), Modifier.size(24.dp), MaterialTheme.colorScheme.tertiary)
        } else {
            val said = stringResource(AccountR.string.account_action_title, action, title)
            TextButton(onAllow, Modifier.semantics { contentDescription = said }) { Text(action, style = MaterialTheme.typography.titleSmall) }
        }
    }

/** Shows nothing on a phone without Health Connect. */
@Composable
internal fun HealthConnectRow(model: AccountViewModel) {
    if (!model.hasHealthConnect) return
    val isAllowed by model.readsHealthConnect.collectAsStateWithLifecycle()
    val message by model.stepsMessage.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { model.importSteps() }
    LifecycleResumeEffect(Unit) {
        model.checkHealthConnect()
        onPauseOrDispose { }
    }
    AllowRow(stringResource(AccountR.string.account_step_history), message ?: stringResource(AccountR.string.account_bring_steps), R.drawable.ic_heartbeat, isAllowed, stringResource(AccountR.string.account_connect)) {
        ask.launch(model.healthPermissions)
    }
}

@Composable
internal fun BatteryRow() {
    val context = LocalContext.current
    ListRow(
        stringResource(AccountR.string.account_battery), subtitle = stringResource(AccountR.string.account_battery_text), icon = R.drawable.ic_lightning,
        onClick = { openBatterySettings(context) },
    )
}

/** vivo and iQOO phones have their own switch. Everyone else gets Android's list, or else Meel's settings page. */
private fun openBatterySettings(context: Context) = context.openScreen(
    Intent().setComponent(ComponentName("com.iqoo.powersaving", "com.iqoo.powersaving.BackgroundHighUsageActivity")),
    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
)
