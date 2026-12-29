package app.meel.feature.today

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.Note
import app.meel.core.design.card
import app.meel.core.design.pressable
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.model.weekDays
import java.time.format.TextStyle
import java.util.Locale

/** "5.7 km to go", or that the goal is done. */
@Composable
internal fun goalLeft(meters: Double, goal: Double, units: Units): String =
    if (meters >= goal) stringResource(R.string.today_goal_reached) else stringResource(R.string.today_distance_to_go, Format.distance(goal - meters, units, 1), Format.distanceUnit(units))

internal fun weekdayLabels(locale: Locale, style: TextStyle = TextStyle.NARROW): List<String> =
    weekDays(locale).map { it.getDisplayName(style, locale) }

/** Distance this week against the goal, and which days counted. */
@Composable
internal fun WeekCard(home: HomeState, onWeek: () -> Unit) {
    val units = home.profile.units
    val total = home.weekDays.sum()
    val goal = home.profile.weeklyGoalM
    val colors = MaterialTheme.colorScheme
    Column(Modifier.pressable(onClick = onWeek).fillMaxWidth().card().summit().padding(horizontal = 18.dp, vertical = 12.dp)) {
        OpenTitle(stringResource(R.string.today_this_week))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.today_value_unit, Format.distance(total, units, 1), Format.distanceUnit(units)), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
            Note(stringResource(R.string.today_of_distance, Format.distance(goal, units, 0), Format.distanceUnit(units)), Modifier.alignByBaseline())
        }
        Text(goalLeft(total, goal, units), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        WeekDots(home.today, home.activeDays, isHollow = true)
    }
}

/** A mountain with a flag on top, the week's goal, faint behind the right side of the card. */
@Composable
private fun Modifier.summit(): Modifier {
    val ink = MaterialTheme.colorScheme.onSurface
    val flag = MaterialTheme.colorScheme.secondary
    return drawBehind {
        val w = size.width
        val foot = size.height * 0.66f
        val peak = Offset(w * 0.78f, size.height * 0.34f)
        drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = 0.14f), ink.copy(alpha = 0f)), peak, w * 0.22f), w * 0.22f, peak)
        val mountain = Path().apply {
            moveTo(w * 0.50f, foot)
            lineTo(w * 0.66f, size.height * 0.47f)
            lineTo(w * 0.70f, size.height * 0.49f)
            lineTo(peak.x, peak.y)
            lineTo(w * 0.86f, size.height * 0.46f)
            lineTo(w * 0.90f, size.height * 0.44f)
            lineTo(w * 1.02f, foot)
            close()
        }
        drawPath(mountain, Brush.verticalGradient(listOf(ink.copy(alpha = 0.16f), ink.copy(alpha = 0f)), peak.y, foot))
        val top = Offset(peak.x, peak.y - 26.dp.toPx())
        drawLine(ink.copy(alpha = 0.6f), peak, top, 1.5.dp.toPx())
        drawPath(
            Path().apply {
                moveTo(top.x, top.y)
                lineTo(top.x + 20.dp.toPx(), top.y + 4.dp.toPx())
                lineTo(top.x + 13.dp.toPx(), top.y + 8.dp.toPx())
                lineTo(top.x + 20.dp.toPx(), top.y + 13.dp.toPx())
                lineTo(top.x, top.y + 12.dp.toPx())
                close()
            },
            flag,
        )
    }
}
