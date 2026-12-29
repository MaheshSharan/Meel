package app.meel.core.design

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * Tap or slide sideways to choose a place on a chart; a tap on the chosen one lets it go.
 * A screen reader steps through the places instead. [indexAt] maps a touch, given the full width, to a place.
 */
@Composable
internal fun Modifier.chartTouch(
    description: String,
    count: Int,
    selected: Int?,
    onSelect: ((Int?) -> Unit)?,
    tip: (Int) -> Tip,
    indexAt: (x: Float, width: Float) -> Int,
): Modifier {
    if (onSelect == null) return semantics { contentDescription = description }
    // The gestures outlive a change of the numbers, so they must not keep the first callbacks.
    val chosen by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val find by rememberUpdatedState(indexAt)
    val haptics = LocalHapticFeedback.current
    fun pick(index: Int?) {
        if (index != chosen) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        select(index)
    }
    fun step(by: Int): Boolean {
        pick(((chosen ?: if (by > 0) -1 else count) + by).coerceIn(0, count - 1))
        return true
    }
    val next = stringResource(R.string.design_next)
    val previous = stringResource(R.string.design_previous)
    return semantics {
        contentDescription = description
        selected?.takeIf { it in 0 until count }?.let { stateDescription = tip(it).let { said -> "${said.note}: ${said.value}" } }
        customActions = listOf(CustomAccessibilityAction(next) { step(1) }, CustomAccessibilityAction(previous) { step(-1) })
    }.pointerInput(count) {
        detectTapGestures { find(it.x, size.width.toFloat()).let { at -> pick(at.takeIf { at != chosen }) } }
    }.pointerInput(count) {
        // Only sideways movement is taken, so the page still scrolls up and down over a chart.
        detectHorizontalDragGestures { change, _ -> pick(find(change.position.x, size.width.toFloat())) }
    }
}
