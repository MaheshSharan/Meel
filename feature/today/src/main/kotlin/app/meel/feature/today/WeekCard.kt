package app.meel.feature.today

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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.Note
import app.meel.core.design.Tip
import app.meel.core.design.card
import app.meel.core.design.contours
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

/** Distance this week against the goal, with a small bar a day. */
@Composable
internal fun WeekCard(home: HomeState, onWeek: () -> Unit) {
    val units = home.profile.units
    val total = home.weekDays.sum()
    val goal = home.profile.weeklyGoalM
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.pressable(onClick = onWeek).fillMaxWidth().card().contours().padding(18.dp)) {
        OpenTitle(stringResource(R.string.today_this_week))
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.today_value_unit, Format.distance(total, units, 1), Format.distanceUnit(units)), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium)
            Note(stringResource(R.string.today_of_distance, Format.distance(goal, units, 0), Format.distanceUnit(units)), Modifier.alignByBaseline())
        }
        Note(goalLeft(total, goal, units))
        val days = weekdayLabels(locale, TextStyle.FULL)
        val resources = LocalResources.current
        BarGraph(
            home.weekDays, weekdayLabels(locale),
            stringResource(R.string.today_distance_each_day_this_week), Modifier.padding(top = 12.dp),
            tip = { Tip(resources.getString(R.string.today_value_unit, Format.distance(home.weekDays[it], units), Format.distanceUnit(units)), days[it]) },
            marked = weekDays().indexOf(home.today.dayOfWeek), height = 52.dp, hasAxis = false,
        )
    }
}
