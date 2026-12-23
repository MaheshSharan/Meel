package app.meel.feature.record

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.MeelButton
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.pressable
import app.meel.core.map.MeelMap
import app.meel.core.map.Position
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.sensors.LiveRun
import app.meel.core.sensors.RecordingService
import app.meel.core.tracking.Analysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LiveViewModel @Inject constructor(account: Account) : ViewModel() {
    val keepsScreenOn = account.profile.map { it?.keepsScreenOn == true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
}

/** The run in progress. [onClosed] is called when it was discarded. */
@Composable
fun LiveScreen(onMinimize: () -> Unit, onClosed: () -> Unit, model: LiveViewModel = hiltViewModel()) {
    val state by RecordingService.state.collectAsStateWithLifecycle()
    val keepsScreenOn by model.keepsScreenOn.collectAsStateWithLifecycle()
    var hasStarted by rememberSaveable { mutableStateOf(false) }
    val window = LocalActivity.current?.window
    DisposableEffect(keepsScreenOn) {
        window?.decorView?.keepScreenOn = keepsScreenOn
        onDispose { window?.decorView?.keepScreenOn = false }
    }
    LaunchedEffect(state == null) {
        if (state != null) hasStarted = true else if (hasStarted && RecordingService.finished.value == null) onClosed()
    }
    val live = state
    if (live == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.Center) {
            Panda(PandaPose.RUN, Modifier.width(200.dp))
        }
    } else {
        Live(live, onMinimize)
    }
}

@Composable
private fun Live(live: LiveRun, onMinimize: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val now = live.snapshot
    var isMapShown by rememberSaveable { mutableStateOf(true) }
    var isDiscarding by remember { mutableStateOf(false) }
    val track = remember(now.points.size) { now.points.map { Position(it.latitude, it.longitude) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().then(if (isMapShown) Modifier.weight(1f) else Modifier.statusBarsPadding().heightIn(min = 72.dp))) {
            if (isMapShown) MeelMap(track, Modifier.fillMaxSize(), live.here?.let { Position(it.latitude, it.longitude) })
            Row(Modifier.fillMaxWidth().then(if (isMapShown) Modifier.statusBarsPadding() else Modifier).padding(12.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
                val fill = if (isMapShown) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceContainer
                if (live.isPaused) RoundIcon(R.drawable.ic_trash, "Discard", { isDiscarding = true }, fill = fill)
                RoundIcon(
                    if (isMapShown) R.drawable.ic_timer else R.drawable.ic_path,
                    if (isMapShown) "Hide map" else "Show map", { isMapShown = !isMapShown }, fill = fill,
                )
                RoundIcon(R.drawable.ic_house, "Home", onMinimize, fill = fill)
            }
        }
        Column(
            Modifier.fillMaxWidth().then(if (isMapShown) Modifier else Modifier.weight(1f))
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            if (isMapShown) Arrangement.spacedBy(16.dp) else Arrangement.SpaceBetween,
        ) {
            Numbers(live, isMapShown)
            Controls(
                live,
                onPause = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); RecordingService.pause(context) },
                onResume = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); RecordingService.resume(context) },
                onFinish = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); RecordingService.finish(context) },
            )
        }
    }
    if (isDiscarding) {
        ConfirmDialog("Discard this activity?", "Its time, distance and route will be deleted.", "Discard", { RecordingService.discard(context) }, { isDiscarding = false })
    }
}

@Composable
private fun Numbers(live: LiveRun, isCompact: Boolean) {
    val now = live.snapshot
    val units = live.units
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 28.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Metric(
                Format.distance(now.distanceM, units), status(live), Modifier.weight(1f), Format.distanceUnit(units),
                if (isCompact) type.displayMedium else type.displayLarge,
            )
            val isResting = live.isPaused || now.isAutoPaused
            Panda(if (isResting) PandaPose.STAND else PandaPose.RUN, Modifier.width(if (isCompact) 72.dp else 96.dp))
        }
        live.targetM?.let { ProgressTrack((now.distanceM / it).toFloat()) }
        val style = if (isCompact) type.headlineMedium else type.displaySmall
        Row {
            Metric(Format.duration(now.movingMillis), "Time", Modifier.weight(1f), style = style)
            Metric(Format.pace(now.movingMillis, now.distanceM, units), "Average ${Format.paceUnit(units)}", Modifier.weight(1f), style = style)
        }
        if (!isCompact) {
            Row {
                Metric(Format.pace(1_000, now.speedMps, units, 0.3), "Pace now ${Format.paceUnit(units)}", Modifier.weight(1f), style = style)
                Metric(Format.climb(now.climbM, units), "Climb, estimate", Modifier.weight(1f), Format.climbUnit(units), style)
            }
            LatestSplits(live)
        }
    }
}

/** The last few whole kilometres or miles, newest first. */
@Composable
private fun LatestSplits(live: LiveRun) {
    val units = live.units
    val whole = (live.snapshot.distanceM / units.splitM).toInt()
    val splits = remember(whole) { Analysis.splits(live.snapshot.points, units.splitM).take(whole).takeLast(4).reversed() }
    Column {
        splits.forEach {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.padding(vertical = 12.dp)) {
                Text("${it.index} ${Format.distanceUnit(units)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(Format.duration(it.movingMillis), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun status(live: LiveRun) = when {
    live.isSaving -> "Saving"
    live.isPaused -> "Paused"
    live.snapshot.isAutoPaused -> "Auto-paused, move to go on"
    live.accuracyM == null -> "Waiting for GPS"
    live.accuracyM!! > 20 -> "Weak GPS"
    live.type == ActivityType.RUN -> "Running"
    else -> "Walking"
}

@Composable
private fun Controls(live: LiveRun, onPause: () -> Unit, onResume: () -> Unit, onFinish: () -> Unit) {
    if (live.isPaused || live.isSaving) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MeelButton("Finish", onFinish, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_stop_fill, isBusy = live.isSaving)
            MeelButton("Resume", onResume, Modifier.weight(1f), icon = R.drawable.ic_play_fill, isEnabled = !live.isSaving)
        }
    } else {
        MeelButton("Pause", onPause, icon = R.drawable.ic_pause_fill)
    }
}

/** Slim bar above the tabs while something is being recorded. */
@Composable
fun LiveBar(onOpen: () -> Unit) {
    val state by RecordingService.state.collectAsStateWithLifecycle()
    val live = state ?: return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).pressable(onClick = onOpen).clip(MaterialTheme.shapes.medium)
            .background(colors.secondary).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (live.type == ActivityType.RUN) R.drawable.ic_person_simple_run else R.drawable.ic_person_simple_walk), null, tint = colors.onSecondary)
        Text(status(live), Modifier.weight(1f), colors.onSecondary, style = MaterialTheme.typography.titleSmall)
        Text(
            "${Format.distance(live.snapshot.distanceM, live.units)} ${Format.distanceUnit(live.units)}  ${Format.duration(live.snapshot.movingMillis)}",
            color = colors.onSecondary, style = MaterialTheme.typography.titleSmall,
        )
    }
}
