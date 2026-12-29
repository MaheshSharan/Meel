package app.meel.feature.today

import app.meel.core.map.paceSteps
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Position
import app.meel.core.model.Profile
import app.meel.core.model.weekStart
import app.meel.core.sensors.StepLog
import app.meel.core.sensors.StepSensor
import app.meel.core.tracking.Streaks
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** How far back every screen of this module looks. */
internal const val HISTORY_YEARS = 5L

data class HomeState(
    val profile: Profile,
    val today: LocalDate,
    val steps: Long,
    val hours: List<Long>,
    /** Metres recorded on each day of this week, in the order of the week. */
    val weekDays: List<Double>,
    val activeDays: Set<LocalDate>,
    /** False in a build without a log that keeps the hours. */
    val hasStepLog: Boolean,
    val streak: Int,
    val bestStreak: Int,
    val latest: Activity?,
    /** The way of the latest activity, for its small picture. Empty without a route. */
    val latestRoute: List<Position>,
    /** How fast each point of that way was, as the map colours it. */
    val latestPaces: List<Int>,
    val lastRun: Activity?,
    val lastWalk: Activity?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    account: Account,
    steps: StepRepository,
    activities: ActivityRepository,
    sensor: StepSensor,
    stepLog: Optional<StepLog>,
) : ViewModel() {
    val hasStepSensor = sensor.exists
    private val hasStepLog = stepLog.isPresent

    private val latestRoute = activities.activities.map { it.firstOrNull() }.distinctUntilChanged().mapLatest { latest ->
        latest?.takeIf { it.hasRoute }?.let { activities.points(it.id) }.orEmpty().let { points ->
            points.map { Position(it.latitude, it.longitude) } to paceSteps(points)
        }
    }

    val state = today().flatMapLatest { today ->
        combine(
            account.profile.filterNotNull(), steps.days(today.minusYears(HISTORY_YEARS), today), steps.hours(today, today), activities.activities, latestRoute,
        ) { profile, days, hours, all, (route, paces) ->
            val active = Streaks.activeDays(days, profile.stepGoal, all)
            val byDay = all.groupBy { it.date }
            HomeState(
                profile, today, days[today] ?: 0, hours[today].orEmpty(),
                weekDays = List(7) { byDay[today.weekStart().plusDays(it.toLong())].orEmpty().sumOf { activity -> activity.distanceM } },
                activeDays = active, hasStepLog = hasStepLog, streak = Streaks.current(active, today), bestStreak = Streaks.longest(active), latest = all.firstOrNull(), latestRoute = route, latestPaces = paces,
                lastRun = all.firstOrNull { it.type == ActivityType.RUN }, lastWalk = all.firstOrNull { it.type == ActivityType.WALK },
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
