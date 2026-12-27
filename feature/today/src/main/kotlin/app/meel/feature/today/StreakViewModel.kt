package app.meel.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.model.Activity
import app.meel.core.model.Profile
import app.meel.core.tracking.Streaks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

class StreakState(val profile: Profile, val today: LocalDate, val activities: List<Activity>, val steps: Map<LocalDate, Long>) {
    val activeDays = Streaks.activeDays(steps, profile.stepGoal, activities)
    val current = Streaks.current(activeDays, today)
    val longest = Streaks.longest(activeDays)
    private val byDay = activities.groupBy { it.date }
    private val first = YearMonth.from((byDay.keys + steps.keys).minOrNull() ?: today)

    fun month(back: Int): YearMonth = YearMonth.from(today).minusMonths(back.toLong())
    fun hasEarlier(back: Int) = month(back) > first
    fun activitiesOn(day: LocalDate) = byDay[day].orEmpty()
    fun reachedGoal(day: LocalDate) = (steps[day] ?: 0) >= profile.stepGoal
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StreakViewModel @Inject constructor(account: Account, steps: StepRepository, activities: ActivityRepository) : ViewModel() {
    val state = today().flatMapLatest { today ->
        combine(account.profile.filterNotNull(), activities.activities, steps.days(today.minusYears(HISTORY_YEARS), today)) { profile, all, days ->
            StreakState(profile, today, all, days)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
