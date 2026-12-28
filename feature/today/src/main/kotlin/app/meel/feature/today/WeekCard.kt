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
import androidx.compose.ui.unit.dp
import app.meel.core.design.BarGraph
import app.meel.core.design.Tip
import app.meel.core.design.Note
import app.meel.core.design.card
import app.meel.core.design.contours
import app.meel.core.design.pressable
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.model.weekDays
import java.time.format.TextStyle
import java.util.Locale

/** "5.7 km to go", or that the goal is done. */
internal fun goalLeft(meters: Double, goal: Double, units: Units): String =
    if (meters >= goal) "Goal reached" else "${Format.distance(goal - meters, units, 1)} ${Format.distanceUnit(units)} to go"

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
        OpenTitle("This week")
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text("${Format.distance(total, units, 1)} ${Format.distanceUnit(units)}", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium)
            Note("of ${Format.distance(goal, units, 0)} ${Format.distanceUnit(units)}", Modifier.alignByBaseline())
        }
        Note(goalLeft(total, goal, units))
        val days = weekdayLabels(locale, TextStyle.FULL)
        BarGraph(
            home.weekDays, weekdayLabels(locale),
            "Distance for each day of this week", Modifier.padding(top = 12.dp),
            tip = { Tip("${Format.distance(home.weekDays[it], units)} ${Format.distanceUnit(units)}", days[it]) },
            marked = weekDays().indexOf(home.today.dayOfWeek), height = 52.dp, hasAxis = false,
        )
    }
}
