package app.meel.core.design

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Android answers at once, without a dialog, after the person has refused twice. */
private const val NO_DIALOG_MILLIS = 350

@Stable
class PermissionState internal constructor(isGranted: Boolean, private val onAsk: () -> Unit) {
    var isGranted by mutableStateOf(isGranted)
        internal set

    fun ask() = onAsk()
}

/**
 * The first name decides. When Android no longer shows its dialog, the app offers its settings page instead.
 * Turn [opensSettings] off for a permission the app can do without.
 */
@Composable
fun rememberPermission(names: List<String>, opensSettings: Boolean = true, onAnswer: (Boolean) -> Unit = {}): PermissionState {
    val context = LocalContext.current
    var isBlocked by remember { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(0L) }
    val holder = remember { arrayOfNulls<PermissionState>(1) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        val isGranted = context.has(names[0])
        holder[0]?.isGranted = isGranted
        if (opensSettings && !isGranted && SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MILLIS) isBlocked = true
        onAnswer(isGranted)
    }
    val state = remember(names) {
        PermissionState(context.has(names[0])) {
            askedAt = SystemClock.elapsedRealtime()
            launcher.launch(names.toTypedArray())
        }.also { holder[0] = it }
    }
    LifecycleResumeEffect(state) {
        state.isGranted = context.has(names[0])
        onPauseOrDispose { }
    }
    if (isBlocked) BlockedDialog { isBlocked = false }
    return state
}

/** Asks for several permissions in one go. Returns the action that asks. */
@Composable
fun rememberPermissionRequest(names: List<String>): () -> Unit {
    val context = LocalContext.current
    var isBlocked by remember { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(0L) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        if (answers.containsValue(false) && SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MILLIS) isBlocked = true
    }
    if (isBlocked) BlockedDialog { isBlocked = false }
    return {
        askedAt = SystemClock.elapsedRealtime()
        launcher.launch(names.toTypedArray())
    }
}

@Composable
private fun BlockedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ConfirmDialog(
        stringResource(R.string.design_permission_off), stringResource(R.string.design_permission_off_text), stringResource(R.string.design_open_settings),
        onConfirm = context::openAppSettings, onDismiss = onDismiss, dismiss = stringResource(R.string.design_not_now), isDanger = false,
    )
}

fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

/** Meel's own page in Android's settings, or the main page on a phone that lacks it. */
fun Context.openAppSettings() {
    val pages = listOf(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (page in pages) {
        try {
            return startActivity(page)
        } catch (e: ActivityNotFoundException) {
            Log.w("Permissions", "No settings page to open: ${e.javaClass.simpleName}")
        }
    }
}
