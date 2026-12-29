package app.meel.feature.today

import app.meel.core.design.R as DesignR
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Tip
import app.meel.core.design.hourLabels
import app.meel.core.design.is24Hour
import app.meel.core.design.pressable
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import java.time.LocalTime

private const val STEPS_PER_MINUTE = 100
@StringRes
internal val FILLS_IN = R.string.today_fills_in

/** The hours come only from Google's log, which can lag behind the total or be missing. A build without it has none. */
@StringRes
internal fun noHoursYet(hasStepLog: Boolean) = if (hasStepLog) R.string.today_no_hours_yet else R.string.today_no_hourly_log

private val Blue = Color(0xFF4AA8FF)
private val Orange = Color(0xFFFF8A3D)

/** Today's steps. The top opens the Steps screen; the chart answers to touch by itself. */
@Composable
internal fun StepsCard(home: HomeState, hasSensor: Boolean, onSteps: () -> Unit) = MeelCard {
    val goal = home.profile.stepGoal
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.pressable(onClick = onSteps)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(DesignR.drawable.ic_chart_bar_fill), null, Modifier.size(22.dp), Blue)
            CardTitle(stringResource(R.string.today_steps_today), Modifier.weight(1f).padding(start = 12.dp))
            Row(
                Modifier.border(1.dp, colors.outlineVariant, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.today_view_all), style = type.labelMedium)
                Icon(painterResource(DesignR.drawable.ic_arrow_right), null, Modifier.size(13.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            StepRing(home.steps / goal.toFloat())
            Column(Modifier.weight(1f)) {
                Text(Format.count(home.steps), style = type.displayMedium, maxLines = 1)
                Note(stringResource(R.string.today_of_goal_dot, Format.count(goal.toLong()), (home.steps * 100 / goal).toString()))
            }
        }
    }
    if (home.steps > 0) {
        HorizontalDivider(Modifier.padding(top = 12.dp), color = colors.outlineVariant)
        Estimates(home)
    }
    HourChart(home)
    if (home.hours.none { it > 0 }) {
        val why = when {
            home.steps > 0 -> noHoursYet(home.hasStepLog)
            hasSensor -> FILLS_IN
            else -> R.string.today_no_step_counter
        }
        Note(stringResource(why), Modifier.padding(top = 8.dp))
    }
}

/** How much of the day's goal is walked, around a pair of footprints. */
@Composable
private fun StepRing(progress: Float) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val shown = progress.coerceIn(0f, 1f)
    Box(
        Modifier.size(84.dp).progressSemantics(shown).drawBehind {
            val width = 8.dp.toPx()
            val inset = Offset(width / 2, width / 2)
            val arc = Size(size.width - width, size.height - width)
            drawArc(track, 0f, 360f, false, inset, arc, style = Stroke(width))
            drawArc(Blue, -90f, 360f * shown, false, inset, arc, style = Stroke(width, cap = StrokeCap.Round))
        },
        Alignment.Center,
    ) { Icon(painterResource(DesignR.drawable.ic_footprints), null, Modifier.size(28.dp), Blue) }
}

/** Distance, time and energy are worked out from the step count, so they say "about". */
@Composable
private fun Estimates(home: HomeState) {
    val units = home.profile.units
    val meters = Format.stepMeters(home.steps)
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        Stat(DesignR.drawable.ic_map_pin, MaterialTheme.colorScheme.onSurface, Format.distance(meters, units, 1), Format.distanceUnit(units), stringResource(R.string.today_distance), Modifier.weight(1f))
        VerticalDivider(color = line)
        Stat(DesignR.drawable.ic_timer, MaterialTheme.colorScheme.onSurface, "${home.steps / STEPS_PER_MINUTE}", stringResource(R.string.today_minutes_unit), stringResource(R.string.today_on_feet), Modifier.weight(1f))
        home.profile.weightKg?.let {
            VerticalDivider(color = line)
            Stat(DesignR.drawable.ic_fire, Orange, Format.count(Format.calories(ActivityType.WALK, it, meters)), stringResource(R.string.today_unit_kcal), stringResource(R.string.today_energy), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(@DrawableRes icon: Int, tint: Color, value: String, unit: String, label: String, modifier: Modifier) {
    val type = MaterialTheme.typography
    Row(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(icon), null, Modifier.padding(top = 3.dp).size(16.dp), tint)
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(value, Modifier.alignByBaseline(), style = type.titleMedium, maxLines = 1)
                Text(unit, Modifier.alignByBaseline(), MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodySmall, maxLines = 1)
            }
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun HourChart(home: HomeState) {
    var picked by rememberSaveable(home.today.toEpochDay()) { mutableStateOf<Int?>(null) }
    val is24 = is24Hour()
    val hasHours = home.hours.any { it > 0 }
    val resources = LocalResources.current
    BarGraph(
        if (hasHours) home.hours.map { it.toDouble() } else List(24) { 0.0 }, hourLabels(is24), stringResource(R.string.today_steps_each_hour),
        Modifier, selected = picked, onSelect = { it: Int? -> picked = it }.takeIf { hasHours },
        tip = { Tip(resources.getQuantityString(R.plurals.today_steps_count, home.hours[it].toInt(), Format.count(home.hours[it])), Format.hourRange(it, is24)) }, tint = Blue, height = 56.dp,
    )
}
