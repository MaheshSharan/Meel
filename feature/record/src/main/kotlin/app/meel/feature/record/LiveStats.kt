package app.meel.feature.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meel.core.design.CardGrid
import app.meel.core.design.LapRow
import app.meel.core.design.MetricCard
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.Tag
import app.meel.core.design.card
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.sensors.LiveRun
import kotlinx.coroutines.delay

/** Every number of the activity in progress, without the map. */
@Composable
internal fun LiveStats(live: LiveRun, me: Profile, actions: LiveActions) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Header(live, me.hasVoice, actions)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 16.dp)) {
            item { Hero(live) }
            item { CardGrid(cards(live, me), Modifier.padding(top = 16.dp)) }
            item { CurrentSplit(live, Modifier.padding(top = 10.dp)) }
            if (live.laps.isNotEmpty()) {
                item { Text("Laps", Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
                items(live.laps.reversed(), key = { it.number }) { lap ->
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
            Text(if (live.type == ActivityType.RUN) "Outdoor run" else "Outdoor walk", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(live)))
                Text(status(live), Modifier.padding(start = 6.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        RoundIcon(R.drawable.ic_map_trifold, "Map", { actions.onStats(false) })
        RoundIcon(if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash, if (hasVoice) "Turn voice coach off" else "Turn voice coach on", actions.onVoice)
        RoundIcon(R.drawable.ic_house, "Home", actions.onMinimize)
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

private fun cards(live: LiveRun, me: Profile): List<@Composable RowScope.() -> Unit> {
    val now = live.snapshot
    val units = live.units
    val pace = Format.paceUnit(units)
    val minutes = now.movingMillis / 60_000.0
    val cadence = live.steps?.takeIf { minutes > 0.3 }?.let { Format.count((it / minutes).toLong()) }
    return buildList {
        add { MetricCard(R.drawable.ic_timer, Format.pace(now.movingMillis, now.distanceM, units), "Average pace", Modifier.weight(1f), pace) }
        add { MetricCard(R.drawable.ic_gauge, Format.pace(1_000, now.speedMps, units, 0.3), "Pace now", Modifier.weight(1f), pace) }
        if (me.heartSensor != null) add { MetricCard(R.drawable.ic_heart, live.heart?.toString() ?: Format.EMPTY, "Heart rate", Modifier.weight(1f), "bpm") }
        add { MetricCard(R.drawable.ic_trend_up, Format.climb(now.climbM, units), "Climb, estimate", Modifier.weight(1f), Format.climbUnit(units)) }
        add { MetricCard(R.drawable.ic_footprints, live.steps?.let(Format::count) ?: Format.EMPTY, "Steps", Modifier.weight(1f)) }
        me.weightKg?.let { weight ->
            add { MetricCard(R.drawable.ic_fire, Format.count(Format.calories(live.type, weight, now.distanceM)), "Energy, estimate", Modifier.weight(1f), "kcal") }
        }
        // Fills the row, so the grid has no hole.
        if (size % 2 == 1) add { MetricCard(R.drawable.ic_lightning, cadence ?: Format.EMPTY, "Cadence", Modifier.weight(1f), "/min") }
    }
}

/** The kilometre or mile being run right now. */
@Composable
private fun CurrentSplit(live: LiveRun, modifier: Modifier) {
    val now = live.snapshot
    val splitM = live.units.splitM
    val done = (now.distanceM / splitM).toInt()
    val begin = remember(done, live.units) { now.points.lastOrNull { it.distanceM <= done * splitM } }
    val meters = now.distanceM - done * splitM
    val millis = now.movingMillis - (begin?.movingMillis ?: 0)
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().card().padding(horizontal = 14.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_flag_fill), null, Modifier.size(18.dp), colors.onSurfaceVariant)
        Text("${if (splitM == 1_000.0) "Kilometre" else "Mile"} ${done + 1}", Modifier.weight(1f), colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        Text("${Format.duration(millis)} · ${Format.pace(millis, meters, live.units, 40.0)} ${Format.paceUnit(live.units)}", style = MaterialTheme.typography.titleSmall)
    }
}

/** Runs between the recorder's updates, which come once a second. */
@Composable
private fun Clock(live: LiveRun) {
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
    val style = MaterialTheme.typography.headlineLarge
    Row(Modifier.clearAndSetSemantics { contentDescription = "Time $main" }) {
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
