package app.meel.feature.activities

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meel.core.design.AreaChart
import app.meel.core.design.CardGrid
import app.meel.core.design.LapRow
import app.meel.core.design.ListRow
import app.meel.core.design.MeelCard
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.Tag
import app.meel.core.design.card
import app.meel.core.design.glow
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.model.Format
import app.meel.core.model.Lap
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MATCHES_SHOWN = 5

/** The numbers in a grid. */
@Composable
internal fun Facts(state: ActivityState) =
    CardGrid(facts(state).map { fact -> { MetricCard(fact.icon, fact.value, fact.label, Modifier.weight(1f), fact.unit) } })

private class Fact(@DrawableRes val icon: Int, val value: String, val unit: String?, val label: String)

private fun facts(state: ActivityState): List<Fact> = buildList {
    val activity = state.activity
    val units = state.profile.units
    add(Fact(R.drawable.ic_path, Format.distance(activity.distanceM, units), Format.distanceUnit(units), "Distance"))
    add(Fact(R.drawable.ic_timer, Format.duration(activity.movingMillis), null, "Moving time"))
    activity.steps?.let { add(Fact(R.drawable.ic_footprints, Format.count(it), null, "Steps")) }
    if (activity.distanceM > 0) {
        add(Fact(R.drawable.ic_gauge, Format.pace(activity.movingMillis, activity.distanceM, units), Format.paceUnit(units), "Average pace"))
    }
    if (activity.climbM != null) add(Fact(R.drawable.ic_trend_up, Format.climb(activity.climbM, units), Format.climbUnit(units), "Climb, estimate"))
    val steps = activity.steps
    if (steps != null && steps > 0 && activity.movingMillis > 60_000) {
        add(Fact(R.drawable.ic_lightning, "${steps * 60_000 / activity.movingMillis}", "/min", "Cadence"))
    }
    val weight = state.profile.weightKg
    if (weight != null && activity.distanceM > 0) {
        add(Fact(R.drawable.ic_fire, Format.count(Format.calories(activity.type, weight, activity.distanceM)), "kcal", "Energy, estimate"))
    }
    activity.averageHeart?.let { add(Fact(R.drawable.ic_heart, "$it", "bpm", "Average heart rate")) }
    activity.maxHeart?.let { add(Fact(R.drawable.ic_heartbeat, "$it", "bpm", "Highest heart rate")) }
    add(Fact(R.drawable.ic_calendar_blank, Format.duration(activity.endedAtMillis - activity.startedAtMillis), null, "Total time"))
}

/** Meelo's comment: a best, a finished distance, or an honest word when nobody moved. */
@Composable
internal fun Praise(state: ActivityState, isFresh: Boolean) {
    val activity = state.activity
    val name = state.profile.name
    val best = state.bests.lastOrNull()
    if (activity.distanceM == 0.0) {
        PandaBanner("No distance this time", "You stayed in one place, so there is no route or map. Time and laps are saved.", PandaPose.STAND)
        return
    }
    if (best == null && !isFresh) return
    val race = listOf(42_195 to "MARATHON", 21_097 to "HALF MARATHON", 10_000 to "10K FINISHER", 5_000 to "5K FINISHER").firstOrNull { activity.distanceM >= it.first }?.second
    Row(Modifier.fillMaxWidth().card().padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Panda(PandaPose.CHEER, Modifier.width(132.dp).glow(), banner = if (best != null) race ?: "NEW BEST" else race)
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(if (activity.type == ActivityType.RUN) "Awesome run, $name!" else "Great walk, $name!", style = MaterialTheme.typography.titleMedium)
            Note("${Format.distance(activity.distanceM, state.profile.units)} ${Format.distanceUnit(state.profile.units)} in ${Format.duration(activity.movingMillis)}")
            if (best != null) Tag("Best ${Format.raceName(best.distanceM)}: ${Format.duration(best.movingMillis)}")
        }
    }
}

@Composable
private fun CardTitle(text: String) = Text(text, Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
internal fun Laps(laps: List<Lap>) = MeelCard {
    CardTitle("Laps")
    // Newest first, so the lap before this one is the next in the list.
    val newestFirst = laps.asReversed()
    newestFirst.forEachIndexed { i, lap ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LapRow(lap, newestFirst.getOrNull(i + 1))
    }
}

/** This time against the other times on the same way. */
@Composable
internal fun SameWay(state: ActivityState, matches: List<Activity>, onOpen: (Long) -> Unit) = MeelCard {
    val colors = MaterialTheme.colorScheme
    val own = state.activity
    val times = matches.size + 1
    val place = matches.count { it.movingMillis < own.movingMillis } + 1
    CardTitle("Same route")
    Note(if (place == 1) "Your fastest of $times times here" else "Number $place of $times times here", Modifier.padding(bottom = 6.dp))
    matches.take(MATCHES_SHOWN).forEach { other ->
        val change = own.movingMillis - other.movingMillis
        HorizontalDivider(color = colors.outlineVariant)
        ListRow(Format.day(other.date), subtitle = other.title, onClick = { onOpen(other.id) }) {
            Column(horizontalAlignment = Alignment.End) {
                Text(Format.duration(other.movingMillis), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${Format.duration(abs(change))} ${if (change <= 0) "faster now" else "slower now"}", color = if (change <= 0) colors.tertiary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
internal fun Charts(state: ActivityState) {
    val trace = state.trace
    val units = state.profile.units
    if (trace.speeds.size > 2) {
        MeelCard {
            CardTitle("Speed")
            AreaChart(trace.speeds, "Speed over the activity", color = MaterialTheme.colorScheme.secondary)
        }
    }
    if (trace.beats.size > 2) {
        MeelCard {
            CardTitle("Heart rate")
            AreaChart(trace.beats, "Heart rate over the activity", color = MaterialTheme.colorScheme.error)
            Note("${trace.heart.minOf { it.bpm }} to ${trace.heart.maxOf { it.bpm }} bpm", Modifier.padding(top = 8.dp))
        }
    }
    if (trace.heights.size > 2) {
        MeelCard {
            CardTitle("Height")
            AreaChart(trace.heights, "Height over the activity")
            val low = Format.climb(trace.heights.min().toDouble(), units)
            val high = Format.climb(trace.heights.max().toDouble(), units)
            val source = if (state.activity.climbSource == ClimbSource.TERRAIN) "Terrain data © Mapterhorn" else "From GPS, corrected once you are online"
            Note("$low to $high ${Format.climbUnit(units)}. $source", Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun Effort(effort: Int?, onRate: (Int) -> Unit) = MeelCard {
    val colors = MaterialTheme.colorScheme
    var level by remember(effort) { mutableFloatStateOf((effort ?: 5).toFloat()) }
    CardTitle("How did it feel?")
    Note(if (effort == null) "Slide to rate it" else "${level.roundToInt()} of 10, ${Format.effort(level.roundToInt()).lowercase()}")
    Slider(
        level, { level = it }, Modifier.semantics { contentDescription = "Effort from 1 to 10" }, valueRange = 1f..10f, steps = 8,
        onValueChangeFinished = { onRate(level.roundToInt()) },
        colors = SliderDefaults.colors(
            thumbColor = colors.primary, activeTrackColor = colors.primary, inactiveTrackColor = colors.surfaceContainerHighest,
            activeTickColor = colors.onPrimary, inactiveTickColor = colors.outline,
        ),
    )
}

/** Longer bar means faster. The quickest full split is blue. */
@Composable
internal fun Splits(state: ActivityState) = MeelCard {
    val colors = MaterialTheme.colorScheme
    val units = state.profile.units
    val speeds = state.splits.map { it.distanceM / it.movingMillis.coerceAtLeast(1) }
    val top = speeds.max()
    val quickest = state.splits.filter { it.distanceM == units.splitM }.takeIf { it.size > 1 }?.minByOrNull { it.movingMillis }
    CardTitle("Splits")
    state.splits.forEachIndexed { i, split ->
        Row(
            Modifier.fillMaxWidth().height(40.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            val isWhole = split.distanceM == units.splitM
            Text(if (isWhole) "${split.index}" else Format.distance(split.distanceM, units, 1), Modifier.width(32.dp), style = MaterialTheme.typography.titleSmall)
            Box(Modifier.weight(1f).height(26.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth((speeds[i] / top).toFloat().coerceIn(0.06f, 1f)).clip(MaterialTheme.shapes.small)
                        .background(if (split == quickest) colors.secondary else colors.surfaceContainerHighest),
                )
            }
            Text(Format.pace(split.movingMillis, split.distanceM, units), Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            Text(
                "+${Format.climb(split.climbM, units)} ${Format.climbUnit(units)}", Modifier.width(56.dp), colors.onSurfaceVariant,
                textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
