package app.meel

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.rememberPermission
import app.meel.core.sensors.RecordingService
import kotlinx.coroutines.delay

/** Offers to carry on with a recording that was cut off when Meel was closed. */
@Composable
internal fun UnfinishedPrompt(model: RootViewModel, hasStarted: Boolean, onCarryOn: () -> Unit) {
    val context = LocalContext.current
    val live by RecordingService.state.collectAsStateWithLifecycle()
    var isUnfinished by remember { mutableStateOf(false) }
    fun carryOn() {
        isUnfinished = false
        RecordingService.resume(context)
        onCarryOn()
    }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) {
        if (it) carryOn()
    }
    // Recording again, so there is nothing left to ask.
    LaunchedEffect(live != null) { if (live != null) isUnfinished = false }
    LaunchedEffect(Unit) {
        delay(2_000) // Android may be restarting the recorder by itself
        isUnfinished = RecordingService.state.value == null && model.hasUnfinished()
    }
    if (isUnfinished && !hasStarted && live == null) {
        ConfirmDialog(
            stringResource(R.string.unfinished_title), stringResource(R.string.unfinished_text), stringResource(R.string.unfinished_carry_on),
            onConfirm = {
                if (location.isGranted) {
                    carryOn()
                } else {
                    isUnfinished = true // stays open, so "Save it" is still there after a refusal
                    location.ask()
                }
            },
            onDismiss = { isUnfinished = false }, dismiss = stringResource(R.string.unfinished_save), onDeny = { RecordingService.finish(context) }, isDanger = false,
        )
    }
}
