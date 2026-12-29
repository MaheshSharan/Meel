package app.meel.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ActivityRow
import app.meel.core.design.MeelCard
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.PeriodMover
import app.meel.core.design.Tag
import app.meel.core.design.glow
import app.meel.core.model.Format
import app.meel.core.model.Span
import app.meel.core.tracking.Streaks
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The streak, the days that counted and the lengths reached so far. */
@Composable
fun StreakScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, model: StreakViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { StreakPage(it, onBack, onOpen) }
}

@Composable
internal fun StreakPage(state: StreakState, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    // Null is today, also after the date rolls over.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val back = Span.MONTH.back(state.today, opened)
    val month = state.month(back)
    val day = picked?.let(LocalDate::ofEpochDay) ?: state.today
    Page(stringResource(R.string.today_streak), onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Hero(state)
            MeelCard {
                PeriodMover(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    { opened = Span.MONTH.opened(state.today, back + 1) }.takeIf { state.hasEarlier(back) },
                    { opened = Span.MONTH.opened(state.today, back - 1) }.takeIf { back > 0 },
                )
                StreakCalendar(state, month, day) { picked = it.takeIf { tapped -> tapped != state.today }?.toEpochDay() }
            }
            PickedDay(state, day, onOpen)
            Milestones(state.longest)
            Note(stringResource(R.string.today_streak_rule))
        }
    }
}

@Composable
private fun Hero(state: StreakState) = MeelCard {
    val isDone = state.today in state.activeDays
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(streakTitle(state.current), style = MaterialTheme.typography.headlineMedium)
            Note(stringResource(streakLine(state.current, isDone)))
        }
        Panda(if (state.current > 0) PandaPose.CHEER else PandaPose.STAND, Modifier.width(112.dp).glow())
    }
    val thisMonth = state.activeDays.count { it.year == state.today.year && it.month == state.today.month }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Metric("${state.longest}", stringResource(R.string.today_longest_days), Modifier.weight(1f))
        Metric("$thisMonth", stringResource(R.string.today_active_days_month), Modifier.weight(1f))
    }
}

@Composable
private fun PickedDay(state: StreakState, day: LocalDate, onOpen: (Long) -> Unit) = MeelCard {
    CardTitle(Format.day(day, state.today))
    val steps = state.steps[day] ?: 0
    val counted = pluralStringResource(R.plurals.today_steps_count, steps.toInt(), Format.count(steps))
    Note(if (state.reachedGoal(day)) stringResource(R.string.today_goal_reached_after, counted) else counted)
    val activities = state.activitiesOn(day)
    if (activities.isEmpty()) Note(stringResource(R.string.today_nothing_recorded))
    activities.forEach { ActivityRow(it, state.profile.units, { onOpen(it.id) }) }
}

@Composable
private fun Milestones(longest: Int) = MeelCard {
    CardTitle(stringResource(R.string.today_milestones))
    Streaks.MILESTONES.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
            row.forEach { days ->
                val isReached = longest >= days
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Text(pluralStringResource(R.plurals.today_days, days, days), style = MaterialTheme.typography.titleMedium)
                    Tag(
                        if (isReached) stringResource(R.string.today_reached) else stringResource(R.string.today_days_more, (days - longest).toString()),
                        fill = if (isReached) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        color = if (isReached) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
