package app.meel.feature.record

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.design.ConfirmDialog
import app.meel.core.map.LocalMapLocked
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import app.meel.core.sensors.RecordingService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Saving an interrupted activity first can take a moment. */
private val START_TIMEOUT = 20.seconds

@HiltViewModel
class LiveViewModel @Inject constructor(private val account: Account) : ViewModel() {
    val profile = account.profile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun switchVoice() = viewModelScope.launch { account.update { it.copy(hasVoice = !it.hasVoice) } }
}

/** What the buttons of the live screen do. */
internal class LiveActions(
    val onStats: (Boolean) -> Unit, val onVoice: () -> Unit, val onMinimize: () -> Unit, val onLock: () -> Unit, val onDiscard: () -> Unit,
)

/** The activity in progress. [onClosed] is called when it was discarded. */
@Composable
fun LiveScreen(onMinimize: () -> Unit, onClosed: () -> Unit, model: LiveViewModel = hiltViewModel()) {
    val state by RecordingService.state.collectAsStateWithLifecycle()
    val profile by model.profile.collectAsStateWithLifecycle()
    var hasStarted by rememberSaveable { mutableStateOf(false) }
    val window = LocalActivity.current?.window
    val keepsScreenOn = profile?.keepsScreenOn == true
    DisposableEffect(keepsScreenOn) {
        window?.decorView?.keepScreenOn = keepsScreenOn
        onDispose { window?.decorView?.keepScreenOn = false }
    }
    LaunchedEffect(state == null) {
        if (state != null) hasStarted = true else if (hasStarted && RecordingService.finished.value == null) onClosed()
    }
    // Android can refuse the start, and then nothing ever arrives here.
    LaunchedEffect(hasStarted) {
        if (hasStarted) return@LaunchedEffect
        delay(START_TIMEOUT)
        // Read at the source, because the copy above stands still while the screen is off.
        if (RecordingService.state.value == null) onClosed()
    }
    val live = state
    val me = profile
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (live != null && me != null) Live(live, me, model::switchVoice, onMinimize) else CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}

@Composable
private fun Live(live: LiveRun, me: Profile, onVoice: () -> Unit, onMinimize: () -> Unit) {
    val context = LocalContext.current
    var isStats by rememberSaveable { mutableStateOf(false) }
    var isDiscarding by remember { mutableStateOf(false) }
    var isLocked by rememberSaveable { mutableStateOf(false) }
    val actions = LiveActions({ isStats = it }, onVoice, onMinimize, { isLocked = true }, { isDiscarding = true })
    BackHandler(isStats) { isStats = false }
    // The lock takes every touch, so a screen reader must not reach the buttons under it either.
    // The map is made of Android views of its own, which are told separately.
    CompositionLocalProvider(LocalMapLocked provides isLocked) {
        Box(if (isLocked) Modifier.clearAndSetSemantics {} else Modifier) {
            if (isStats) LiveStats(live, me, actions) else LiveMap(live, me, actions)
        }
    }
    if (isDiscarding) {
        ConfirmDialog(stringResource(R.string.record_discard_title), stringResource(R.string.record_discard_text), stringResource(R.string.record_discard), { RecordingService.discard(context) }, { isDiscarding = false })
    }
    if (isLocked) TouchLock { isLocked = false }
}
