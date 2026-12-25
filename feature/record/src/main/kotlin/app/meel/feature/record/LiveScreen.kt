package app.meel.feature.record

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.design.ButtonKind
import app.meel.core.design.CardGrid
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.LapRow
import app.meel.core.design.MeelButton
import app.meel.core.design.Metric
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.card
import app.meel.core.design.pressable
import app.meel.core.map.MeelMap
import app.meel.core.map.Position
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import app.meel.core.sensors.RecordingService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LiveViewModel @Inject constructor(private val account: Account) : ViewModel() {
    val profile = account.profile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun switchVoice() = viewModelScope.launch { account.update { it.copy(hasVoice = !it.hasVoice) } }
}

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
    val live = state
    val me = profile
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (live != null && me != null) Live(live, me, model::switchVoice, onMinimize)
    }
}

@Composable
private fun Live(live: LiveRun, me: Profile, onVoice: () -> Unit, onMinimize: () -> Unit) {
    val context = LocalContext.current
    var isMapShown by rememberSaveable { mutableStateOf(false) }
    var isDiscarding by remember { mutableStateOf(false) }
    var isLocked by rememberSaveable { mutableStateOf(false) }
    val header = @Composable { modifier: Modifier -> Header(live, me.hasVoice, isMapShown, { isMapShown = it }, onVoice, onMinimize, modifier) }
    val controls = @Composable { Controls(live, { isLocked = true }, { isDiscarding = true }) }

    if (isMapShown) {
        val track = remember(live.snapshot.points.size) { live.snapshot.points.map { Position(it.latitude, it.longitude) } }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                MeelMap(track, Modifier.fillMaxSize(), live.here?.let { Position(it.latitude, it.longitude) })
                header(Modifier.statusBarsPadding().padding(12.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.background).padding(12.dp))
            }
            Column(
                Modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                MapNumbers(live)
                controls()
            }
        }
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            header(Modifier.padding(vertical = 12.dp))
            Numbers(live, me, Modifier.weight(1f))
            Column(Modifier.padding(top = 10.dp)) { controls() }
        }
    }
    if (isDiscarding) {
        ConfirmDialog("Discard this activity?", "Its time, laps, distance and route will be deleted.", "Discard", { RecordingService.discard(context) }, { isDiscarding = false })
    }
    if (isLocked) TouchLock { isLocked = false }
}

@Composable
private fun Header(
    live: LiveRun, hasVoice: Boolean, isMapShown: Boolean, onMap: (Boolean) -> Unit, onVoice: () -> Unit, onMinimize: () -> Unit, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (live.type == ActivityType.RUN) "Outdoor run" else "Outdoor walk", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isGood = live.isTicking && live.accuracyM != null && live.accuracyM!! <= 20
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (isGood) colors.tertiary else colors.outline))
                Text(status(live), Modifier.padding(start = 6.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        Row(Modifier.clip(CircleShape).background(colors.surfaceContainerHigh).padding(4.dp)) {
            ViewTab(R.drawable.ic_timer, "Timer", !isMapShown) { onMap(false) }
            ViewTab(R.drawable.ic_map_trifold, "Map", isMapShown) { onMap(true) }
        }
        RoundIcon(if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash, if (hasVoice) "Turn voice coach off" else "Turn voice coach on", onVoice)
        RoundIcon(R.drawable.ic_house, "Home", onMinimize)
    }
}

@Composable
private fun RowScope.ViewTab(@DrawableRes icon: Int, label: String, isSelected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp, 40.dp).clip(CircleShape).background(if (isSelected) colors.primary else Color.Transparent)
            .selectable(isSelected, role = Role.Tab, onClick = onSelect),
        Alignment.Center,
    ) { Icon(painterResource(icon), label, Modifier.size(20.dp), if (isSelected) colors.onPrimary else colors.onSurfaceVariant) }
}

private fun status(live: LiveRun) = when {
    live.isSaving -> "Saving"
    live.isPaused -> "Paused"
    live.snapshot.isAutoPaused -> "Auto-paused, move to go on"
    live.accuracyM == null -> "Finding GPS"
    live.accuracyM!! > 20 -> "Weak GPS"
    else -> "Live GPS"
}

/** Clock, numbers and laps. */
@Composable
private fun Numbers(live: LiveRun, me: Profile, modifier: Modifier) {
    val now = live.snapshot
    val units = live.units
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 8.dp)) {
        item { Clock(live, Modifier.padding(top = 12.dp, bottom = 20.dp)) }
        live.targetM?.let { target ->
            item {
                Column(Modifier.padding(bottom = 18.dp)) {
                    ProgressTrack((now.distanceM / target).toFloat())
                    Note(
                        "${(now.distanceM / target * 100).toInt()}% of ${Format.distance(target, units, 0)} ${Format.distanceUnit(units)}",
                        Modifier.fillMaxWidth().padding(top = 6.dp), TextAlign.Center,
                    )
                }
            }
        }
        item {
            val pace = Format.paceUnit(units)
            CardGrid(
                listOf(
                    { MetricCard(R.drawable.ic_path, Format.distance(now.distanceM, units), "Distance", Modifier.weight(1f), Format.distanceUnit(units)) },
                    { MetricCard(R.drawable.ic_footprints, live.steps?.let(Format::count) ?: Format.EMPTY, "Steps", Modifier.weight(1f)) },
                    { MetricCard(R.drawable.ic_timer, Format.pace(now.movingMillis, now.distanceM, units), "Average pace", Modifier.weight(1f), pace) },
                    { MetricCard(R.drawable.ic_gauge, Format.pace(1_000, now.speedMps, units, 0.3), "Pace now", Modifier.weight(1f), pace) },
                    { MetricCard(R.drawable.ic_trend_up, Format.climb(now.climbM, units), "Climb, estimate", Modifier.weight(1f), Format.climbUnit(units)) },
                    {
                        val weight = me.weightKg
                        val minutes = now.movingMillis / 60_000.0
                        if (weight != null) {
                            MetricCard(R.drawable.ic_fire, Format.count(Format.calories(live.type, weight, now.distanceM)), "Energy, estimate", Modifier.weight(1f), "kcal")
                        } else {
                            val cadence = live.steps?.takeIf { minutes > 0.3 }?.let { Format.count((it / minutes).toLong()) }
                            MetricCard(R.drawable.ic_lightning, cadence ?: Format.EMPTY, "Cadence", Modifier.weight(1f), "/min")
                        }
                    },
                ),
            )
        }
        if (live.laps.isNotEmpty()) {
            item { Text("Laps", Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge) }
            items(live.laps.reversed(), key = { it.number }) { lap ->
                Column {
                    LapRow(lap, live.laps.getOrNull(lap.number - 2))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

/** Runs between the recorder's updates, which come once a second. */
@Composable
private fun Clock(live: LiveRun, modifier: Modifier) {
    var millis by remember { mutableLongStateOf(live.clockMillis()) }
    LaunchedEffect(live) {
        while (true) {
            millis = live.clockMillis()
            if (!live.isTicking) break
            delay(40)
        }
    }
    val colors = MaterialTheme.colorScheme
    val main = Format.duration(millis)
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Time $main" }, Alignment.Center) {
        // Sized to the screen, so an hour still fits and large text settings cannot push it off.
        val size = with(LocalDensity.current) { (maxWidth / if (main.length > 5) 5.6f else 4.6f).toSp() }
        val style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size)
        val color = if (live.isTicking) colors.onBackground else colors.onSurfaceVariant
        Row {
            Digits(main, style, color, Modifier.alignByBaseline())
            Text(".", Modifier.alignByBaseline(), colors.secondary, style = style.copy(fontSize = size * 0.62f))
            Digits(Format.hundredths(millis), style.copy(fontSize = size * 0.62f), colors.onSurfaceVariant, Modifier.alignByBaseline())
        }
    }
}

/** Every digit gets the same width, so the clock does not shake. */
@Composable
private fun Digits(text: String, style: TextStyle, color: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val width = with(LocalDensity.current) { remember(style) { ('0'..'9').maxOf { measurer.measure("$it", style).size.width } }.toDp() }
    Row(modifier) {
        text.forEach { char ->
            Text("$char", Modifier.alignByBaseline().then(if (char.isDigit()) Modifier.width(width) else Modifier), color, textAlign = TextAlign.Center, style = style, softWrap = false)
        }
    }
}

@Composable
private fun MapNumbers(live: LiveRun) {
    val now = live.snapshot
    val units = live.units
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val style = MaterialTheme.typography.headlineSmall
        Metric(Format.distance(now.distanceM, units), "Distance", Modifier.weight(1f), Format.distanceUnit(units), style)
        Metric(Format.duration(now.movingMillis), "Time", Modifier.weight(1f), style = style)
        Metric(Format.pace(now.movingMillis, now.distanceM, units), "Average", Modifier.weight(1.1f), Format.paceUnit(units), style)
        Metric(live.steps?.let(Format::count) ?: Format.EMPTY, "Steps", Modifier.weight(0.9f), style = style)
    }
}

@Composable
private fun Controls(live: LiveRun, onLock: () -> Unit, onDiscard: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    fun act(action: () -> Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        action()
    }
    val isStopped = live.isPaused || live.isSaving
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isStopped) {
            MeelButton("Finish", { act { RecordingService.finish(context) } }, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_stop_fill, isBusy = live.isSaving)
            MeelButton("Resume", { act { RecordingService.resume(context) } }, Modifier.weight(1f), icon = R.drawable.ic_play_fill, isEnabled = !live.isSaving)
        } else {
            MeelButton("Lap", { act { RecordingService.lap(context) } }, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_flag_fill)
            MeelButton("Pause", { act { RecordingService.pause(context) } }, Modifier.weight(1.5f), icon = R.drawable.ic_pause_fill)
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.SpaceEvenly) {
        SmallAction(R.drawable.ic_lock, "Lock touch", MaterialTheme.colorScheme.onSurface, onLock)
        if (live.isPaused && !live.isSaving) SmallAction(R.drawable.ic_trash, "Discard", MaterialTheme.colorScheme.error, onDiscard)
    }
}

@Composable
private fun SmallAction(@DrawableRes icon: Int, text: String, color: Color, onClick: () -> Unit) = TextButton(onClick) {
    Icon(painterResource(icon), null, Modifier.size(18.dp), color)
    Text(text, Modifier.padding(start = 8.dp), color, style = MaterialTheme.typography.titleSmall)
}

/** Swallows every touch, for a phone in a pocket or a sweaty hand. */
@Composable
private fun TouchLock(onUnlock: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    BackHandler { }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        // Beside the button, not around it: a parent that takes every touch would also cancel the long press.
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        )
        Row(
            Modifier.navigationBarsPadding().padding(bottom = 72.dp).card().combinedClickable(
                onClick = {},
                onLongClickLabel = "Unlock",
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onUnlock()
                },
            ).padding(horizontal = 28.dp, vertical = 18.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_lock_open), null, Modifier.size(22.dp))
            Text("Hold to unlock", style = MaterialTheme.typography.titleMedium)
        }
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
        Text(if (live.isPaused) "Paused" else "Recording", Modifier.weight(1f), colors.onSecondary, style = MaterialTheme.typography.titleSmall)
        Text(
            "${Format.distance(live.snapshot.distanceM, live.units)} ${Format.distanceUnit(live.units)}  ${Format.duration(live.snapshot.movingMillis)}",
            color = colors.onSecondary, style = MaterialTheme.typography.titleSmall,
        )
    }
}
