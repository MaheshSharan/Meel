package app.meel.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meel.core.design.IconNote
import app.meel.core.design.R
import app.meel.core.model.weekDays
import app.meel.feature.today.R as TodayR
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** A month. A filled circle is the step goal, a figure is a run or walk, and a faint fill marks a day that counts without the goal. */
@Composable
internal fun StreakCalendar(state: StreakState, month: YearMonth, picked: LocalDate, onPick: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val blanks = weekDays(locale).indexOf(month.atDay(1).dayOfWeek)
    val cells = List(blanks) { null } + List(month.lengthOfMonth()) { month.atDay(it + 1) }
    Column(Modifier.padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdayLabels(locale).forEach {
                Text(it, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) Spacer(Modifier.weight(1f)) else DayCell(state, day, day == picked, Modifier.weight(1f)) { onPick(day) }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.padding(top = 10.dp)) {
            Box(Modifier.padding(top = 2.dp, end = 6.dp).size(14.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))
            Text(stringResource(TodayR.string.today_step_goal), Modifier.padding(end = 18.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            IconNote(R.drawable.ic_person_simple_walk, stringResource(TodayR.string.today_run_or_walk))
        }
    }
}

@Composable
private fun DayCell(state: StreakState, day: LocalDate, isPicked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isGoal = state.reachedGoal(day)
    val hasActivity = state.activitiesOn(day).any { it.distanceM > 0 }
    val goalSaid = stringResource(TodayR.string.today_said_goal_reached)
    val recordedSaid = stringResource(TodayR.string.today_said_recorded)
    val said = listOfNotNull(
        day.format(DateTimeFormatter.ofPattern("d MMMM")), goalSaid.takeIf { isGoal }, recordedSaid.takeIf { hasActivity },
    ).joinToString()
    val ink = when {
        isGoal -> colors.onTertiary
        day > state.today -> colors.outline
        else -> colors.onSurface
    }
    Box(
        modifier.height(52.dp).selectable(isPicked, enabled = day <= state.today, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = said },
        Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 44.dp).size(44.dp).clip(CircleShape).background(
                when {
                    isGoal -> colors.tertiary
                    hasActivity -> colors.tertiary.copy(alpha = 0.22f)
                    else -> Color.Transparent
                },
            )
                .border(2.dp, if (isPicked) colors.onSurface else Color.Transparent, CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${day.dayOfMonth}", Modifier.padding(top = if (hasActivity) 4.dp else 11.dp), ink, style = MaterialTheme.typography.titleSmall)
            if (hasActivity) Icon(painterResource(R.drawable.ic_person_simple_walk), null, Modifier.size(14.dp), ink)
        }
    }
}
