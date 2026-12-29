package app.meel.feature.today

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.StepRepository
import app.meel.core.data.today
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Goals
import app.meel.core.model.Profile
import app.meel.core.sensors.StepLog
import app.meel.core.tracking.StepTrends
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val USUAL_DAYS = 28L
private const val OPENED = "opened"

/** What a step count is shown as. Distance and energy are worked out from the steps. */
enum class StepMeasure(@StringRes val label: Int) {
    STEPS(R.string.today_steps), DISTANCE(R.string.today_distance), ENERGY(R.string.today_energy);

    fun value(steps: Long, me: Profile): Double = when (this) {
        STEPS -> steps.toDouble()
        DISTANCE -> Format.stepMeters(steps)
        ENERGY -> me.weightKg?.let { Format.calories(ActivityType.WALK, it, Format.stepMeters(steps)).toDouble() } ?: 0.0
    }

    fun text(steps: Long, me: Profile): String = when (this) {
        STEPS -> Format.count(steps)
        DISTANCE -> Format.distance(value(steps, me), me.units, 1)
        ENERGY -> Format.count(value(steps, me).toLong())
    }

    /** What one of the shown unit holds of [value], which counts distance in metres. */
    fun perUnit(me: Profile): Double = if (this == DISTANCE) me.units.splitM else 1.0

    fun unit(me: Profile, resources: Resources): String = when (this) {
        STEPS -> resources.getString(R.string.today_unit_steps)
        DISTANCE -> Format.distanceUnit(me.units)
        ENERGY -> resources.getString(R.string.today_unit_kcal)
    }

    /** The number with its unit: "1,204 steps" or "0.8 km". */
    fun amount(steps: Long, me: Profile, resources: Resources): String = when (this) {
        STEPS -> resources.getQuantityString(R.plurals.today_steps_count, steps.toInt(), text(steps, me))
        else -> resources.getString(R.string.today_value_unit, text(steps, me), unit(me, resources))
    }
}

data class StepsState(
    val profile: Profile,
    val today: LocalDate,
    /** Totals for the last years. */
    val days: Map<LocalDate, Long>,
    /** The day that is open, and its 24 hours. No hours are known for days that came from another app. */
    val date: LocalDate,
    val hours: List<Long>,
    /** The usual running total at the end of each hour. */
    val usual: List<Long>,
    /** False in a build without a log that keeps the hours. */
    val hasStepLog: Boolean,
) {
    /** The first day with steps, where paging back ends. */
    val first: LocalDate = days.keys.minOrNull() ?: today
}

private class OpenDay(val date: LocalDate, val hours: List<Long>, val usual: List<Long>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StepsViewModel @Inject constructor(
    private val account: Account,
    private val steps: StepRepository,
    private val saved: SavedStateHandle,
    stepLog: Optional<StepLog>,
) : ViewModel() {
    /** The epoch day that is open, or null for today, which moves on at midnight. */
    private val opened = saved.getStateFlow<Long?>(OPENED, null)
    private val hasStepLog = stepLog.isPresent

    val state = today().flatMapLatest { today ->
        val day = opened.flatMapLatest { openDay(it?.let(LocalDate::ofEpochDay)?.coerceAtMost(today) ?: today) }
        combine(account.profile.filterNotNull(), steps.days(today.minusYears(HISTORY_YEARS), today), day) { me, days, open ->
            StepsState(me, today, days, open.date, open.hours, open.usual, hasStepLog)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun openDay(date: LocalDate) = steps.hours(date.minusDays(USUAL_DAYS), date).map { hours ->
        OpenDay(date, hours[date].orEmpty(), StepTrends.usualDay(hours.filterKeys { it != date }.values))
    }

    /** Positive goes to earlier days. */
    fun move(days: Int) {
        val today = state.value?.today ?: return
        show((opened.value?.let(LocalDate::ofEpochDay) ?: today).minusDays(days.toLong()))
    }

    fun show(date: LocalDate) {
        val today = state.value?.today ?: return
        saved[OPENED] = if (date >= today) null else maxOf(date, today.minusDays(HISTORY_YEARS * 365)).toEpochDay()
    }

    fun changeGoal(steps: Int) = viewModelScope.launch {
        account.update { Goals.changeSteps(it, steps) }
    }
}
