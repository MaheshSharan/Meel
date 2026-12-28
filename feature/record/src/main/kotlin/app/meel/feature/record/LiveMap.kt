package app.meel.feature.record

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meel.core.design.Fades
import app.meel.core.design.Metric
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.Stat
import app.meel.core.design.StatRows
import app.meel.core.design.Tag
import app.meel.core.design.glow
import app.meel.core.map.GrowingTrack
import app.meel.core.map.MapContent
import app.meel.core.map.MeelMap
import app.meel.core.map.distanceMarks
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Position
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import app.meel.core.tracking.RouteState
import app.meel.feature.record.R as RecordR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val SIDE_WIDTH = 360.dp
/** The top buttons and the status bar, which a tall sheet leaves free. */
private val TOP_ROOM = 120.dp
private const val DRAG_TO_OPEN = -24f
private const val LARGE_TEXT = 1.3f
private val WARNING = Color(0xFFF0A63C)

/** The whole screen is the map, with the numbers that matter most in a sheet below. */
@Composable
internal fun LiveMap(live: LiveRun, me: Profile, actions: LiveActions) {
    val density = LocalDensity.current
    var sheetHeight by remember { mutableIntStateOf(0) }
    val points = live.snapshot.points
    val track = remember { GrowingTrack() }
    // A long run has many thousand points, so they are not gone through on the main thread.
    val content by produceState(MapContent(route = live.route), points.size, live.route, live.units) {
        value = withContext(Dispatchers.Default) {
            MapContent(track.positions(points), marks = distanceMarks(points, live.units), route = live.route)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Lying on its side a phone has no room below the map.
        val isWide = maxWidth >= 600.dp && maxWidth > maxHeight && maxHeight < 600.dp
        val side = if (isWide) SIDE_WIDTH else 0.dp
        Box(Modifier.fillMaxSize().padding(end = side)) {
            MeelMap(
                content, Modifier.fillMaxSize(), live.here?.let { Position(it.latitude, it.longitude) },
                topInset = 80.dp, bottomInset = if (isWide) 0.dp else with(density) { sheetHeight.toDp() },
            )
            Box(Modifier.fillMaxWidth().height(132.dp).background(Fades.veil))
            TopControls(live, me.hasVoice, actions, Modifier.statusBarsPadding().padding(12.dp))
        }
        if (isWide) Sheet(live, me.maxHeartRate, actions, Modifier.align(Alignment.CenterEnd).width(side).fillMaxHeight().verticalScroll(rememberScrollState()))
        else Sheet(
            live, me.maxHeartRate, actions,
            // With large text the sheet can need more than the screen has, and then scrolls under the top buttons.
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight - TOP_ROOM)
                .onSizeChanged { sheetHeight = it.height }.verticalScroll(rememberScrollState()),
        )
    }
}

@Composable
private fun TopControls(live: LiveRun, hasVoice: Boolean, actions: LiveActions, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.End) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { GpsChip(live) }
            RoundIcon(R.drawable.ic_gauge, stringResource(RecordR.string.record_all_numbers), { actions.onStats(true) }, fill = colors.surfaceContainerLow)
            RoundIcon(
                if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash, stringResource(if (hasVoice) RecordR.string.record_voice_off else RecordR.string.record_voice_on),
                actions.onVoice, fill = colors.surfaceContainerLow,
            )
            RoundIcon(R.drawable.ic_house, stringResource(RecordR.string.record_home), actions.onMinimize, fill = colors.surfaceContainerLow)
        }
        when (live.routeState) {
            RouteState.OFF -> Tag(stringResource(RecordR.string.record_off_route), fill = colors.error, color = colors.onError)
            RouteState.JOINING -> Tag(stringResource(RecordR.string.record_head_to_route), fill = colors.surfaceContainerLow)
            else -> Unit
        }
        LapFlash(live.laps)
    }
}

@Composable
internal fun GpsChip(live: LiveRun, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.clip(CircleShape).background(colors.surfaceContainerLow).padding(horizontal = 14.dp, vertical = 9.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(statusColor(live)))
        Text(status(live), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun statusColor(live: LiveRun): Color {
    val colors = MaterialTheme.colorScheme
    val accuracy = live.accuracyM
    return when {
        live.isGpsLost && !live.isPaused && !live.isSaving -> WARNING
        !live.isTicking || accuracy == null -> colors.outline
        accuracy <= FAIR_ACCURACY_M -> colors.tertiary
        else -> WARNING
    }
}

private const val FINE_ACCURACY_M = 8
private const val FAIR_ACCURACY_M = 20

@Composable
internal fun status(live: LiveRun): String {
    val accuracy = live.accuracyM
    return when {
        live.isSaving -> stringResource(RecordR.string.record_saving)
        live.isPaused -> stringResource(RecordR.string.record_paused)
        // Before auto-pause, which cannot end without a signal.
        live.isGpsLost -> stringResource(RecordR.string.record_gps_lost)
        live.snapshot.isAutoPaused -> stringResource(RecordR.string.record_auto_paused)
        accuracy == null -> stringResource(RecordR.string.record_finding_gps)
        accuracy <= FINE_ACCURACY_M -> stringResource(RecordR.string.record_gps_excellent)
        accuracy <= FAIR_ACCURACY_M -> stringResource(RecordR.string.record_gps_good)
        else -> stringResource(RecordR.string.record_gps_weak)
    }
}

@Composable
private fun Sheet(live: LiveRun, maxHeartRate: Int?, actions: LiveActions, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(SheetShape).background(colors.surfaceContainer).background(Fades.surface).border(1.dp, colors.outlineVariant, SheetShape)
            .navigationBarsPadding().padding(horizontal = 20.dp),
    ) {
        Handle { actions.onStats(true) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Distance(live)
                Tag(goalText(live))
            }
            Meelo(live, Modifier.width(112.dp))
        }
        SheetNumbers(live, maxHeartRate, Modifier.padding(top = 14.dp))
        Controls(live, actions, Modifier.padding(top = 16.dp))
    }
}

/** Tapped or pulled up, it opens the page with every number. */
@Composable
private fun Handle(onOpen: () -> Unit) {
    var pulled by remember { mutableIntStateOf(0) }
    val showAll = stringResource(RecordR.string.record_show_all_numbers)
    val name = stringResource(RecordR.string.record_all_numbers)
    Box(
        Modifier.fillMaxWidth().draggable(
            rememberDraggableState { pulled += it.toInt() }, Orientation.Vertical,
            onDragStarted = { pulled = 0 }, onDragStopped = { if (pulled < DRAG_TO_OPEN) onOpen() },
        ).clickable(onClickLabel = showAll, role = Role.Button, onClick = onOpen).height(32.dp).semantics { contentDescription = name },
        Alignment.Center,
    ) { Box(Modifier.size(44.dp, 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)) }
}

/** The largest number on the screen needs no label, only screen readers get one. */
@Composable
internal fun Distance(live: LiveRun, modifier: Modifier = Modifier) {
    val value = Format.distance(live.snapshot.distanceM, live.units)
    val unit = Format.distanceUnit(live.units)
    val said = stringResource(RecordR.string.record_distance_said, value, unit)
    Row(modifier.clearAndSetSemantics { contentDescription = said }, Arrangement.spacedBy(6.dp)) {
        val style = MaterialTheme.typography.displayLarge
        // A marathon still fits, also with large text settings.
        Text(
            value, Modifier.weight(1f, fill = false).alignByBaseline(), style = style, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(style.fontSize / 3, style.fontSize, 1.sp),
        )
        Text(unit, Modifier.alignByBaseline(), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
    }
}

/** Runs or walks along, and waits when the clock does. */
@Composable
internal fun Meelo(live: LiveRun, modifier: Modifier) {
    val pose = when {
        !live.isTicking -> PandaPose.STAND
        live.type == ActivityType.RUN -> PandaPose.RUN
        else -> PandaPose.WALK
    }
    Panda(pose, modifier.glow())
}

@Composable
private fun SheetNumbers(live: LiveRun, maxHeartRate: Int?, modifier: Modifier) {
    val now = live.snapshot
    val style = MaterialTheme.typography.titleLarge
    // Three side by side leave no room for large digits.
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        StatRows(
            listOfNotNull(
                Stat(Format.duration(now.movingMillis), stringResource(RecordR.string.record_time)),
                Stat(Format.pace(now.movingMillis, now.distanceM, live.units), stringResource(RecordR.string.record_avg_pace), Format.paceUnit(live.units)),
                live.heart?.let { Stat("$it", stringResource(RecordR.string.record_heart_rate), stringResource(RecordR.string.record_unit_bpm)) },
            ),
            modifier,
        )
        return
    }
    Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Metric(Format.duration(now.movingMillis), stringResource(RecordR.string.record_time), Modifier.weight(1f), style = style)
        Line()
        Metric(Format.pace(now.movingMillis, now.distanceM, live.units), stringResource(RecordR.string.record_avg_pace), Modifier.weight(1f), Format.paceUnit(live.units), style)
        live.heart?.let {
            Line()
            Metric("$it", heartLabel(it, maxHeartRate), Modifier.weight(1f), stringResource(RecordR.string.record_unit_bpm), style)
        }
    }
}

@Composable
private fun Line() = VerticalDivider(Modifier.height(36.dp), color = MaterialTheme.colorScheme.outlineVariant)
