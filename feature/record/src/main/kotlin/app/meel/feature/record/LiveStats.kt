package app.meel.feature.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.meel.core.design.LapRow
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.Tag
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import app.meel.feature.record.R as RecordR
import kotlinx.coroutines.delay

/** Every number of the activity in progress, without the map. */
@Composable
internal fun LiveStats(live: LiveRun, me: Profile, actions: LiveActions) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Header(live, me.hasVoice, actions)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 16.dp)) {
            item { Hero(live) }
            item { LiveGroups(live, me, Modifier.padding(top = 16.dp)) }
            if (live.laps.isNotEmpty()) {
                item { Text(stringResource(RecordR.string.record_laps), Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
                item { CurrentLap(live) }
                items(live.laps.asReversed(), key = { it.number }) { lap ->
                    Column {
                        LapRow(lap, live.laps.getOrNull(lap.number - 2))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        Controls(live, actions, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Header(live: LiveRun, hasVoice: Boolean, actions: LiveActions) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (live.type == ActivityType.RUN) RecordR.string.record_outdoor_run else RecordR.string.record_outdoor_walk), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(live)))
                Text(status(live), Modifier.padding(start = 6.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
        RoundIcon(R.drawable.ic_map_trifold, stringResource(RecordR.string.record_map), { actions.onStats(false) })
        RoundIcon(if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash, stringResource(if (hasVoice) RecordR.string.record_voice_off else RecordR.string.record_voice_on), actions.onVoice)
        RoundIcon(R.drawable.ic_house, stringResource(RecordR.string.record_home), actions.onMinimize)
    }
}

@Composable
private fun Hero(live: LiveRun) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                Distance(live)
                Clock(live)
                Tag(goalText(live))
            }
            Meelo(live, Modifier.width(122.dp))
        }
        progress(live)?.let { ProgressTrack(it) }
    }
}

/** Runs between the recorder's updates, which come once a second. */
@Composable
private fun Clock(live: LiveRun) {
    var millis by remember { mutableLongStateOf(live.clockMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(live, lifecycle) {
        // Nobody sees the hundredths with the screen off, and the loop would keep the phone busy.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                millis = live.clockMillis()
                if (!live.isTicking) break
                delay(40)
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val main = Format.duration(millis)
    val style = MaterialTheme.typography.headlineLarge
    val said = stringResource(RecordR.string.record_time_said, main)
    Row(Modifier.clearAndSetSemantics { contentDescription = said }) {
        Digits(main, style, if (live.isTicking) colors.onBackground else colors.onSurfaceVariant, Modifier.alignByBaseline())
        Text(".", Modifier.alignByBaseline(), colors.secondary, style = MaterialTheme.typography.titleLarge)
        Digits(Format.hundredths(millis), MaterialTheme.typography.titleLarge, colors.onSurfaceVariant, Modifier.alignByBaseline())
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
