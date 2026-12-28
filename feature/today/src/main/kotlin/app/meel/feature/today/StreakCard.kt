package app.meel.feature.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.card
import app.meel.core.design.glow
import app.meel.core.design.pressable
import app.meel.core.model.weekStart
import app.meel.feature.today.R as TodayR
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun streakTitle(days: Int) = if (days > 0) pluralStringResource(TodayR.plurals.today_day_streak, days, days) else stringResource(TodayR.string.today_start_streak)

@StringRes
internal fun streakLine(days: Int, isTodayDone: Boolean) = when {
    isTodayDone -> TodayR.string.today_streak_done
    days > 0 -> TodayR.string.today_streak_keep
    else -> TodayR.string.today_streak_begin
}

/** The streak and which days of this week counted. */
@Composable
internal fun StreakCard(home: HomeState, onStreak: () -> Unit) {
    val isDone = home.today in home.activeDays
    Column(Modifier.pressable(onClick = onStreak).fillMaxWidth().card().padding(18.dp)) {
        OpenTitle(streakTitle(home.streak))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note(stringResource(streakLine(home.streak, isDone)), Modifier.weight(1f))
            Panda(if (home.streak > 0) PandaPose.CHEER else PandaPose.STAND, Modifier.width(88.dp).glow(), isMoving = false)
        }
        WeekDots(home.today, home.activeDays)
    }
}

@Composable
private fun WeekDots(today: LocalDate, activeDays: Set<LocalDate>) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
        repeat(7) { offset ->
            val day = today.weekStart().plusDays(offset.toLong())
            val isActive = day in activeDays
            val said = stringResource(if (isActive) TodayR.string.today_day_active else TodayR.string.today_day_nothing, day.dayOfWeek.getDisplayName(TextStyle.FULL, locale))
            Column(
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = said
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (isActive) colors.tertiary else colors.surfaceContainerHigh)
                        .border(2.dp, if (day == today) colors.onSurface else colors.outlineVariant, CircleShape),
                    Alignment.Center,
                ) { if (isActive) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), colors.onTertiary) }
                Text(weekdayLabels(locale)[offset], Modifier.padding(top = 4.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
