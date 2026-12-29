package app.meel.feature.today

import app.meel.core.tracking.Streaks
import app.meel.core.design.contours
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Color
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

private val GOLD = Color(0xFFF5B942)

/** The streak, the next one to reach and which days of this week counted, warmed by a gold light. */
@Composable
internal fun StreakCard(home: HomeState, onStreak: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isDone = home.today in home.activeDays
    Column(
        Modifier.pressable(onClick = onStreak).fillMaxWidth().card().contours()
            .drawBehind {
                val corner = Offset(size.width * 0.08f, 0f)
                drawRect(Brush.radialGradient(listOf(GOLD.copy(alpha = 0.16f), Color.Transparent), corner, size.width * 0.75f))
            }
            .padding(18.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_fire), null, Modifier.size(24.dp), GOLD)
            Box(Modifier.weight(1f)) { OpenTitle(streakTitle(home.streak)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Note(stringResource(streakLine(home.streak, isDone)))
                Streaks.MILESTONES.firstOrNull { it > home.streak }?.let { next ->
                    val left = next - home.streak
                    Text(pluralStringResource(TodayR.plurals.today_streak_next, left, left, next), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleSmall)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxWidth(home.streak / next.toFloat()).fillMaxHeight().background(GOLD))
                    }
                }
                Text(
                    pluralStringResource(TodayR.plurals.today_streak_best, home.bestStreak, home.bestStreak), Modifier.padding(top = 10.dp),
                    colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
                )
            }
            Panda(if (home.streak > 0) PandaPose.CHEER else PandaPose.STAND, Modifier.width(96.dp).glow())
        }
        WeekDots(home.today, home.activeDays)
    }
}

@Composable
internal fun WeekDots(today: LocalDate, activeDays: Set<LocalDate>, isHollow: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().padding(top = if (isHollow) 6.dp else 10.dp), Arrangement.SpaceBetween) {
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
                val mark = when {
                    isActive -> R.drawable.ic_check
                    day == today -> R.drawable.ic_person_simple_walk
                    day < today -> R.drawable.ic_minus
                    else -> null
                }
                // The week counts in green, the streak in gold, so the two rows are told apart.
                val done = if (isHollow) colors.tertiary else GOLD
                Box(
                    Modifier.size(if (isHollow) 26.dp else 32.dp).clip(CircleShape)
                        .background(if (isActive) done else if (isHollow) Color.Transparent else colors.surfaceContainerHigh)
                        .border(2.dp, if (day == today) colors.onSurface else if (isHollow) colors.surfaceContainerHighest else colors.outlineVariant, CircleShape),
                    Alignment.Center,
                ) {
                    if (mark != null) {
                        val tint = if (isActive) Color.Black else if (day == today) colors.onSurface else colors.outline
                        Icon(painterResource(mark), null, Modifier.size(if (isHollow) 14.dp else 16.dp), tint)
                    }
                }
                Text(weekdayLabels(locale)[offset], Modifier.padding(top = 4.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
