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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import app.meel.feature.activities.R as Strings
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
        PandaBanner(stringResource(Strings.string.praise_no_distance_title), stringResource(Strings.string.praise_no_distance_text), PandaPose.STAND)
        return
    }
    if (best == null && !isFresh) return
    val race = listOf(42_195 to Strings.string.race_marathon, 21_097 to Strings.string.race_half_marathon, 10_000 to Strings.string.race_10k, 5_000 to Strings.string.race_5k).firstOrNull { activity.distanceM >= it.first }?.second
    Row(Modifier.fillMaxWidth().card().padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Panda(PandaPose.CHEER, Modifier.width(132.dp).glow(), banner = (race ?: Strings.string.race_new_best.takeIf { best != null })?.let { stringResource(it) })
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(cheer(activity.type, activity.distanceM, name, best != null), style = MaterialTheme.typography.titleMedium)
            val distance = Format.distance(activity.distanceM, state.profile.units)
            Note(stringResource(Strings.string.praise_distance_time, distance, Format.distanceUnit(state.profile.units), Format.duration(activity.movingMillis)))
            if (best != null) Tag(stringResource(Strings.string.praise_best, Format.raceName(best.distanceM), Format.duration(best.movingMillis)))
        }
    }
}

/** Saved for distances worth it: a short outing gets a plain well done. */
@Composable
private fun cheer(type: ActivityType, meters: Double, name: String, isBest: Boolean) = stringResource(
    when {
        meters < 1_000 && !isBest -> Strings.string.cheer_saved
        type == ActivityType.RUN -> Strings.string.cheer_run
        else -> Strings.string.cheer_walk
    },
    name,
)

@Composable
internal fun CardTitle(text: String) = Text(text, Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
internal fun Laps(laps: List<Lap>) = MeelCard {
    CardTitle(stringResource(Strings.string.laps_title))
    // Newest first, so the lap before this one is the next in the list.
    val newestFirst = laps.asReversed()
    newestFirst.take(LAPS_SHOWN).forEachIndexed { i, lap ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LapRow(lap, newestFirst.getOrNull(i + 1))
    }
    if (laps.size > LAPS_SHOWN) {
        val total = Format.count(laps.size.toLong())
        Note(pluralStringResource(Strings.plurals.laps_cut_off, laps.size, LAPS_SHOWN, total), Modifier.padding(top = 8.dp))
    }
}

/** This time against the other times on the same way. */
@Composable
internal fun SameWay(state: ActivityState, matches: List<Activity>, onOpen: (Long) -> Unit) = MeelCard {
    val colors = MaterialTheme.colorScheme
    val own = state.activity
    val times = matches.size + 1
    val place = matches.count { it.movingMillis < own.movingMillis } + 1
    CardTitle(stringResource(Strings.string.same_route))
    val standing = if (place == 1) {
        pluralStringResource(Strings.plurals.same_route_fastest, times, times)
    } else {
        pluralStringResource(Strings.plurals.same_route_place, times, place, times)
    }
    Note(standing, Modifier.padding(bottom = 6.dp))
    matches.take(MATCHES_SHOWN).forEach { other ->
        val change = own.movingMillis - other.movingMillis
        HorizontalDivider(color = colors.outlineVariant)
        ListRow(Format.day(other.date), subtitle = other.title, onClick = { onOpen(other.id) }) {
            Column(horizontalAlignment = Alignment.End) {
                Text(Format.duration(other.movingMillis), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (change <= 0) Strings.string.same_route_faster else Strings.string.same_route_slower, Format.duration(abs(change))), color = if (change <= 0) colors.tertiary else colors.onSurfaceVariant,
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
    CardTitle(stringResource(Strings.string.effort_title))
    val rated = level.roundToInt()
    Note(if (effort == null) stringResource(Strings.string.effort_unrated) else stringResource(Strings.string.effort_rated, rated, Format.effort(rated).lowercase()))
    val spoken = stringResource(Strings.string.effort_slider)
    Slider(
        level, { level = it }, Modifier.semantics { contentDescription = spoken }, valueRange = 1f..10f, steps = 8,
        onValueChangeFinished = { onRate(level.roundToInt()) },
        colors = SliderDefaults.colors(
            thumbColor = colors.primary, activeTrackColor = colors.primary, inactiveTrackColor = colors.surfaceContainerHighest,
            activeTickColor = colors.onPrimary, inactiveTickColor = colors.outline,
        ),
    )
}
