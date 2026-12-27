package app.meel.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.LapRow
import app.meel.core.design.ListRow
import app.meel.core.design.MeelCard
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
import app.meel.core.model.Format
import app.meel.core.model.Lap
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MATCHES_SHOWN = 5

/** The page draws every row at once, so a list without end has to stop somewhere. */
private const val LAPS_SHOWN = 200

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
            Text(cheer(activity.type, activity.distanceM, name, best != null), style = MaterialTheme.typography.titleMedium)
            Note("${Format.distance(activity.distanceM, state.profile.units)} ${Format.distanceUnit(state.profile.units)} in ${Format.duration(activity.movingMillis)}")
            if (best != null) Tag("Best ${Format.raceName(best.distanceM)}: ${Format.duration(best.movingMillis)}")
        }
    }
}

/** Saved for distances worth it: a short outing gets a plain well done. */
private fun cheer(type: ActivityType, meters: Double, name: String, isBest: Boolean) = when {
    meters < 1_000 && !isBest -> "Saved, $name"
    type == ActivityType.RUN -> "Awesome run, $name!"
    else -> "Great walk, $name!"
}

@Composable
internal fun CardTitle(text: String) = Text(text, Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
internal fun Laps(laps: List<Lap>) = MeelCard {
    CardTitle("Laps")
    // Newest first, so the lap before this one is the next in the list.
    val newestFirst = laps.asReversed()
    newestFirst.take(LAPS_SHOWN).forEachIndexed { i, lap ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LapRow(lap, newestFirst.getOrNull(i + 1))
    }
    if (laps.size > LAPS_SHOWN) Note("The latest $LAPS_SHOWN of ${Format.count(laps.size.toLong())} laps are shown.", Modifier.padding(top = 8.dp))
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
