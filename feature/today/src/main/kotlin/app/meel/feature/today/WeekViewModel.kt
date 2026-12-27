package app.meel.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.model.Activity
import app.meel.core.model.Goals
import app.meel.core.model.Profile
import app.meel.core.model.weekStart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class WeekState(val profile: Profile, val today: LocalDate, val activities: List<Activity>, val steps: Map<LocalDate, Long>) {
    private val first = (activities.map { it.date } + steps.keys).minOrNull() ?: today

    /** The weekly goal in kilometres or miles. */
    val goal = Goals.weekly(profile)
    val canLower get() = goal > Goals.WEEKLY.first
    val canRaise get() = goal < Goals.WEEKLY.last

    fun start(back: Int): LocalDate = today.weekStart().minusWeeks(back.toLong())
    fun hasEarlier(back: Int) = start(back) > first
    fun days(back: Int) = List(7) { start(back).plusDays(it.toLong()) }.map { day ->
        WeekDay(day, activities.filter { it.date == day }, steps[day] ?: 0)
    }
}

class WeekDay(val date: LocalDate, val activities: List<Activity>, val steps: Long) {
    val distanceM = activities.sumOf { it.distanceM }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WeekViewModel @Inject constructor(private val account: Account, steps: StepRepository, activities: ActivityRepository) : ViewModel() {
    val state = today().flatMapLatest { today ->
        combine(account.profile.filterNotNull(), activities.activities, steps.days(today.minusYears(HISTORY_YEARS), today)) { profile, all, days ->
            WeekState(profile, today, all, days)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun changeGoal(by: Int) = viewModelScope.launch { account.update { Goals.changeWeekly(it, by) } }
}
