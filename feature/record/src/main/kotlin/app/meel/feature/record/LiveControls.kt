package app.meel.feature.record

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.Fades
import app.meel.core.design.MeelButton
import app.meel.core.design.R
import app.meel.core.design.card
import app.meel.core.design.holdable
import app.meel.core.design.pressable
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.sensors.LiveRun
import app.meel.core.sensors.RecordingService
import app.meel.feature.record.R as RecordR

/** One big button while moving. Finish and discard only show up after a pause, so neither is hit by accident. */
@Composable
internal fun Controls(live: LiveRun, actions: LiveActions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    fun act(action: () -> Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        action()
    }
    Column(modifier) {
        if (live.isPaused || live.isSaving) {
            // The longer label can wrap, and both buttons then grow together.
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                // A second tap on Pause lands here, so finishing takes a hold.
                MeelButton(
                    stringResource(RecordR.string.record_hold_to_finish), { act { RecordingService.finish(context) } }, Modifier.weight(1f).fillMaxHeight(), ButtonKind.SECONDARY, R.drawable.ic_stop_fill,
                    isBusy = live.isSaving, holdLabel = stringResource(RecordR.string.record_finish),
                )
                MeelButton(stringResource(RecordR.string.record_resume), { act { RecordingService.resume(context) } }, Modifier.weight(1f).fillMaxHeight(), icon = R.drawable.ic_play_fill, isEnabled = !live.isSaving)
            }
        } else {
            MeelButton(stringResource(RecordR.string.record_pause), { act { RecordingService.pause(context) } }, icon = R.drawable.ic_pause_fill)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceEvenly) {
            SmallAction(R.drawable.ic_lock, stringResource(RecordR.string.record_lock_touch), MaterialTheme.colorScheme.onSurface, actions.onLock)
            when {
                live.isSaving -> Unit
                live.isPaused -> SmallAction(R.drawable.ic_trash, stringResource(RecordR.string.record_discard), MaterialTheme.colorScheme.error, actions.onDiscard)
                else -> SmallAction(R.drawable.ic_flag_fill, stringResource(RecordR.string.record_add_lap), MaterialTheme.colorScheme.onSurface) { act { RecordingService.lap(context) } }
            }
        }
    }
}

@Composable
private fun SmallAction(@DrawableRes icon: Int, text: String, color: Color, onClick: () -> Unit) = TextButton(onClick) {
    Icon(painterResource(icon), null, Modifier.size(18.dp), color)
    Text(text, Modifier.padding(start = 8.dp), color, style = MaterialTheme.typography.titleSmall)
}

/** Swallows every touch, for a phone in a pocket or a sweaty hand. */
@Composable
internal fun TouchLock(onUnlock: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    BackHandler { }
    val unlock = stringResource(RecordR.string.record_unlock)
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        // Beside the button, not around it: a parent that takes every touch would also cancel the long press.
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        )
        Row(
            Modifier.navigationBarsPadding().padding(bottom = 72.dp).holdable(unlock) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onUnlock()
            }.card().padding(horizontal = 28.dp, vertical = 18.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_lock_open), null, Modifier.size(22.dp))
            Text(stringResource(RecordR.string.record_hold_to_unlock), style = MaterialTheme.typography.titleMedium)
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
            .background(Fades.action).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (live.type == ActivityType.RUN) R.drawable.ic_person_simple_run else R.drawable.ic_person_simple_walk), null, tint = colors.onPrimary)
        Text(stringResource(if (live.isPaused) RecordR.string.record_paused else RecordR.string.record_recording), Modifier.weight(1f), colors.onPrimary, style = MaterialTheme.typography.titleSmall)
        Text(
            "${Format.distance(live.snapshot.distanceM, live.units)} ${Format.distanceUnit(live.units)}  ${Format.duration(live.snapshot.movingMillis)}",
            color = colors.onPrimary, style = MaterialTheme.typography.titleSmall,
        )
    }
}
