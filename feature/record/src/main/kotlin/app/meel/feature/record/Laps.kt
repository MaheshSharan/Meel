package app.meel.feature.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.Tag
import app.meel.core.model.Format
import app.meel.core.model.Lap
import app.meel.core.sensors.LiveRun
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private val FLASH_TIME = 6.seconds

/** The lap still running, above the finished ones. */
@Composable
internal fun CurrentLap(live: LiveRun) {
    val last = live.laps.lastOrNull() ?: return
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleMedium
    val distance = Format.distance(live.snapshot.distanceM - last.distanceM, live.units)
    // Wraps below the label when large text leaves no room beside it.
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween) {
        Text(stringResource(R.string.record_lap_now, (last.number + 1).toString()), color = colors.secondary, style = style)
        Text("$distance ${Format.distanceUnit(live.units)} · ${Format.duration((live.snapshot.movingMillis - last.totalMillis).coerceAtLeast(0))}", style = style)
    }
    HorizontalDivider(color = colors.outlineVariant)
}

/** Says on the map how the lap just taken went, then gets out of the way. */
@Composable
internal fun LapFlash(laps: List<Lap>) {
    // Laps taken before this screen opened are not news.
    var seen by rememberSaveable { mutableIntStateOf(laps.size) }
    var flashing by remember { mutableStateOf<Lap?>(null) }
    LaunchedEffect(laps.size) {
        if (laps.size <= seen) return@LaunchedEffect
        seen = laps.size
        flashing = laps.last()
        delay(FLASH_TIME)
        flashing = null
    }
    val lap = flashing ?: return
    val said = stringResource(R.string.record_lap_done, lap.number.toString(), Format.duration(lap.lapMillis))
    val change = laps.getOrNull(lap.number - 2)?.let { " · ${Format.lapChange(lap.lapMillis, it.lapMillis)}" }.orEmpty()
    Tag(
        "$said$change", Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        fill = MaterialTheme.colorScheme.surfaceContainerLow,
    )
}
