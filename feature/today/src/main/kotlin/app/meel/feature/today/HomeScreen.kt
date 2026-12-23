package app.meel.feature.today

import android.Manifest
import androidx.compose.foundation.background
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
import app.meel.core.design.Metric
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.SectionTitle
import app.meel.core.design.pressable
import app.meel.core.design.rememberPermission
import app.meel.core.model.Activity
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
            account.profile.filterNotNull(), steps.days(today.minusDays(STREAK_DAYS), today), steps.hours(today), activities.activities,
        ) { profile, days, hours, all ->
            val active = days.filterValues { it >= profile.stepGoal }.keys + all.map { it.date }
            HomeState(
                profile, today, days[today] ?: 0, hours,
                weekDistanceM = all.filter { it.date >= today.weekStart() }.sumOf { it.distanceM },
                activeDays = active, streak = Analysis.streak(active, today), latest = all.firstOrNull(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HomeScreen(onStart: (isWalk: Boolean) -> Unit, onOpen: (Long) -> Unit, model: HomeViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val home = state ?: return
    val steps = rememberPermission(listOf(Manifest.permission.ACTIVITY_RECOGNITION))

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Text(greeting(home.profile.name), Modifier.semantics { heading() }.padding(top = 24.dp, bottom = 20.dp), style = MaterialTheme.typography.headlineLarge)
        StartBar { onStart(false) }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            Tile("Run", PandaPose.RUN, Modifier.weight(1f)) { onStart(false) }
            Tile("Walk", PandaPose.WAVE, Modifier.weight(1f)) { onStart(true) }
        }
        SectionTitle("Steps today")
        when {
            !model.hasStepSensor -> Note("This phone has no step counter. Runs and walks still work.")
            !steps.isGranted -> PandaBanner("Count my steps", "Tap to allow physical activity. Meel counts all day, even when closed.", PandaPose.WAVE, onClick = steps::ask)
            else -> Steps(home)
        }
        SectionTitle("This week")
        Week(home)
        Spacer(Modifier.height(20.dp))
        if (home.streak > 0) {
            PandaBanner("${home.streak}-day streak", if (home.today in home.activeDays) "Today is done. See you tomorrow." else "Move today to keep it going.", PandaPose.CHEER)
        } else {
            PandaBanner("Start a streak", "Reach your step goal or record something today.", PandaPose.STAND)
        }
        home.latest?.let {
            SectionTitle("Latest")
            ActivityRow(it, home.profile.units, { onOpen(it.id) })
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun greeting(name: String): String = when (LocalTime.now().hour) {
    in 4..11 -> "Good morning, $name"
    in 12..16 -> "Good afternoon, $name"
    else -> "Good evening, $name"
}

@Composable
private fun StartBar(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).clip(CircleShape).background(colors.primary)
            .heightIn(min = 64.dp).padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Where to today?", Modifier.weight(1f), colors.onPrimary, style = MaterialTheme.typography.titleLarge)
        Row(
            Modifier.clip(CircleShape).background(colors.background).padding(horizontal = 18.dp, vertical = 14.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_play_fill), null, Modifier.size(16.dp))
            Text("Start", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun Tile(title: String, pose: PandaPose, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.pressable(onClick = onClick).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Panda(pose, Modifier.width(84.dp), isMoving = false)
    }
}

@Composable
private fun Steps(home: HomeState) {
    val goal = home.profile.stepGoal
    Metric(Format.count(home.steps), "of ${Format.count(goal.toLong())} goal", style = MaterialTheme.typography.displayMedium)
    ProgressTrack(home.steps / goal.toFloat(), Modifier.padding(top = 14.dp, bottom = 24.dp))
    if (home.hours.any { it > 0 }) {
        BarChart(
            home.hours.map { it.toDouble() },
            List(24) { if (it % 6 == 0) listOf("12a", "6a", "12p", "6p")[it / 6] else "" },
            "Steps for each hour of today", height = 84.dp,
        )
    }
}

@Composable
private fun Week(home: HomeState) {
    val units = home.profile.units
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Metric(
        Format.distance(home.weekDistanceM, units, 1), "of ${Format.distance(home.profile.weeklyGoalM, units, 0)} ${Format.distanceUnit(units)} goal",
        unit = Format.distanceUnit(units), style = MaterialTheme.typography.displaySmall,
    )
    ProgressTrack((home.weekDistanceM / home.profile.weeklyGoalM).toFloat(), Modifier.padding(top = 12.dp, bottom = 20.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        repeat(7) { offset ->
            val day = home.today.weekStart().plusDays(offset.toLong())
            val isActive = day in home.activeDays
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(if (isActive) colors.primary else colors.surfaceContainer)
                        .semantics { contentDescription = "${day.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}, ${if (isActive) "active" else "not active"}" },
                    Alignment.Center,
                ) { if (isActive) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), colors.onPrimary) }
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), Modifier.padding(top = 6.dp),
                    if (day == home.today) colors.onSurface else colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
