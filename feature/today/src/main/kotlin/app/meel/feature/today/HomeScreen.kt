package app.meel.feature.today

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.design.ActivityRow
import app.meel.core.design.BarChart
import app.meel.core.design.Fades
import app.meel.core.design.IconNote
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.Tag
import app.meel.core.design.card
import app.meel.core.design.contours
import app.meel.core.design.pressable
import app.meel.core.design.rememberPermission
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.model.weekStart
import app.meel.core.sensors.StepSensor
import app.meel.core.tracking.Analysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import javax.inject.Inject

private const val STREAK_DAYS = 400L

data class HomeState(
    val profile: Profile,
    val today: LocalDate,
    val steps: Long,
    val hours: List<Long>,
    val weekDistanceM: Double,
    val activeDays: Set<LocalDate>,
    val streak: Int,
    val latest: Activity?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    account: Account,
    steps: StepRepository,
    activities: ActivityRepository,
    sensor: StepSensor,
) : ViewModel() {
    val hasStepSensor = sensor.exists

    val state = today().flatMapLatest { today ->
        combine(
            account.profile.filterNotNull(), steps.days(today.minusDays(STREAK_DAYS), today), steps.hours(today, today), activities.activities,
        ) { profile, days, hours, all ->
            val active = days.filterValues { it >= profile.stepGoal }.keys + all.map { it.date }
            HomeState(
                profile, today, days[today] ?: 0, hours[today].orEmpty(),
                weekDistanceM = all.filter { it.date >= today.weekStart() }.sumOf { it.distanceM },
                activeDays = active, streak = Analysis.streak(active, today), latest = all.firstOrNull(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HomeScreen(onStart: (isWalk: Boolean) -> Unit, onSteps: () -> Unit, onOpen: (Long) -> Unit, onLog: () -> Unit, onAccount: () -> Unit, model: HomeViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val home = state ?: return
    val steps = rememberPermission(listOf(Manifest.permission.ACTIVITY_RECOGNITION))
    HomePage(home, model.hasStepSensor && !steps.isGranted, steps::ask, onStart, onSteps, onOpen, onLog, onAccount)
}

@Composable
internal fun HomePage(
    home: HomeState, needsSteps: Boolean, onAllow: () -> Unit, onStart: (isWalk: Boolean) -> Unit, onSteps: () -> Unit, onOpen: (Long) -> Unit, onLog: () -> Unit, onAccount: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Header(home.profile.name, onAccount)
        StartBar { onStart(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Run", "Outdoor", R.drawable.ic_path, PandaPose.RUN, Modifier.weight(1f)) { onStart(false) }
            Tile("Walk", "Daily", R.drawable.ic_footprints, PandaPose.WALK, Modifier.weight(1f)) { onStart(true) }
        }
        if (needsSteps) PandaBanner("Count my steps", "Tap to allow physical activity. Meel counts all day, even when closed.", PandaPose.WAVE, onClick = onAllow)
        Steps(home, onSteps)
        Week(home)
        Streak(home)
        home.latest?.let { Latest(it, home.profile, onOpen, onLog) }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Header(name: String, onAccount: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val hour = LocalTime.now().hour
    val (greeting, line) = when (hour) {
        in 4..11 -> "Good morning" to "Ready for a morning run?"
        in 12..16 -> "Good afternoon" to "Time to stretch your legs?"
        in 17..20 -> "Good evening" to "Ready for an evening run?"
        else -> "Good evening" to "A short walk before bed?"
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$greeting, $name", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Note(line)
        }
        Box(
            Modifier.pressable(onClick = onAccount).size(48.dp).clip(CircleShape).background(colors.surfaceContainerHigh)
                .border(1.5.dp, colors.outline, CircleShape).semantics { contentDescription = "Account" },
            Alignment.Center,
        ) { Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun StartBar(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).clip(CircleShape).background(Fades.surface)
            .border(1.dp, colors.outlineVariant, CircleShape).heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_path), null, Modifier.size(24.dp), colors.onSurfaceVariant)
        Text("Where to today?", Modifier.weight(1f), colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.clip(CircleShape).background(Fades.action).padding(horizontal = 20.dp, vertical = 14.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_play_fill), null, Modifier.size(16.dp), colors.onPrimary)
            Text("Start", color = colors.onPrimary, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun Tile(title: String, text: String, @DrawableRes icon: Int, pose: PandaPose, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.pressable(onClick = onClick).card()) {
        Panda(pose, Modifier.align(Alignment.BottomEnd).padding(top = 10.dp, end = 4.dp, bottom = 6.dp).width(104.dp), isMoving = false)
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            IconNote(icon, text, Modifier.padding(top = 4.dp))
        }
    }
}

/** Distance, time and energy come from the step count, so they say "about". */
@Composable
private fun Steps(home: HomeState, onSteps: () -> Unit) {
    val goal = home.profile.stepGoal
    val units = home.profile.units
    MeelCard(Modifier.pressable(onClick = onSteps)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle("Steps today", Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(Format.count(home.steps), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
            Note("of ${Format.count(goal.toLong())}", Modifier.alignByBaseline().weight(1f))
            Tag("${home.steps * 100 / goal}%", Modifier.alignByBaseline(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }
        ProgressTrack(home.steps / goal.toFloat(), Modifier.padding(top = 10.dp, bottom = 12.dp))
        if (home.steps > 0) {
            val meters = Format.stepMeters(home.steps)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IconNote(R.drawable.ic_path, "about ${Format.distance(meters, units, 1)} ${Format.distanceUnit(units)}")
                IconNote(R.drawable.ic_timer, "${(home.steps / 100).coerceAtLeast(1)} min")
                home.profile.weightKg?.let { IconNote(R.drawable.ic_fire, "${Format.count(Format.calories(ActivityType.WALK, it, meters))} kcal") }
            }
        }
        val hasHours = home.hours.any { it > 0 }
        BarChart(
            if (hasHours) home.hours.map { it.toDouble() } else List(24) { 0.0 },
            HourLabels,
            "Steps for each hour of today", Modifier.padding(top = 16.dp), marked = LocalTime.now().hour, height = 110.dp, hasGrid = true,
        )
        if (!hasHours) Note(if (home.steps > 0) NO_HOURS_YET else FILLS_IN, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Week(home: HomeState) {
    val units = home.profile.units
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxWidth().card().contours().padding(18.dp)) {
        CardTitle("This week")
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text("${Format.distance(home.weekDistanceM, units, 1)} ${Format.distanceUnit(units)}", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium)
            Note("of ${Format.distance(home.profile.weeklyGoalM, units, 0)} ${Format.distanceUnit(units)} goal", Modifier.alignByBaseline())
        }
        ProgressTrack((home.weekDistanceM / home.profile.weeklyGoalM).toFloat(), Modifier.padding(top = 10.dp, bottom = 18.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            repeat(7) { offset ->
                val day = home.today.weekStart().plusDays(offset.toLong())
                val isActive = day in home.activeDays
                val isToday = day == home.today
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(if (isActive) colors.secondary else colors.surfaceContainerHigh)
                            .border(1.5.dp, if (isToday && !isActive) colors.secondary else colors.outlineVariant, CircleShape)
                            .semantics { contentDescription = "${day.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}, ${if (isActive) "active" else "nothing yet"}" },
                        Alignment.Center,
                    ) {
                        Icon(
                            painterResource(if (isActive) R.drawable.ic_check else R.drawable.ic_minus), null, Modifier.size(18.dp),
                            if (isActive) colors.onSecondary else colors.outline.copy(alpha = if (day > home.today) 0.45f else 1f),
                        )
                    }
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), Modifier.padding(top = 6.dp),
                        if (isToday) colors.onSurface else colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Streak(home: HomeState) = if (home.streak > 0) {
    PandaBanner("${home.streak}-day streak", if (home.today in home.activeDays) "Today is done. See you tomorrow!" else "Move today to keep it going.", PandaPose.CHEER)
} else {
    PandaBanner("Start a streak", "Reach your step goal or record something today.", PandaPose.STAND)
}

@Composable
private fun Latest(activity: Activity, me: Profile, onOpen: (Long) -> Unit, onLog: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Latest activity", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            TextButton(onLog) {
                Text("View all", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.ic_arrow_right), null, Modifier.padding(start = 6.dp).size(16.dp), MaterialTheme.colorScheme.secondary)
            }
        }
        ActivityRow(activity, me.units, { onOpen(activity.id) }, Modifier.card().padding(horizontal = 14.dp))
    }
}
