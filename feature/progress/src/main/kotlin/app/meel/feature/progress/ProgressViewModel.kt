package app.meel.feature.progress

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.today
import app.meel.core.model.Activity
import app.meel.core.model.BestEffort
import app.meel.core.model.Format
import app.meel.core.model.Profile
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

private const val MINUTE_MILLIS = 60_000.0

/** What the bars count. Values are in the unit shown: kilometres or miles, minutes, or a number. */
enum class Measure(@StringRes val label: Int) {
    DISTANCE(R.string.progress_distance), TIME(R.string.progress_time), ACTIVITIES(R.string.progress_activities);

    fun value(activities: List<Activity>, me: Profile): Double = when (this) {
        DISTANCE -> activities.sumOf { it.distanceM } / me.units.splitM
        TIME -> activities.sumOf { it.movingMillis } / MINUTE_MILLIS
        ACTIVITIES -> activities.size.toDouble()
    }

    fun text(activities: List<Activity>, me: Profile, resources: Resources): String = when (this) {
        DISTANCE -> resources.getString(R.string.progress_value_unit, Format.distance(activities.sumOf { it.distanceM }, me.units, 1), Format.distanceUnit(me.units))
        TIME -> Format.hoursMinutes(activities.sumOf { it.movingMillis })
        ACTIVITIES -> resources.getQuantityString(R.plurals.progress_activity_count, activities.size, activities.size)
    }

    /** "1.2 km more" or "20 min less". */
    fun change(now: List<Activity>, before: List<Activity>, me: Profile, resources: Resources): String {
        val more = value(now, me) - value(before, me)
        val amount = when (this) {
            DISTANCE -> resources.getString(R.string.progress_value_unit, Format.distance(abs(more) * me.units.splitM, me.units, 1), Format.distanceUnit(me.units))
            TIME -> Format.hoursMinutes((abs(more) * MINUTE_MILLIS).toLong())
            ACTIVITIES -> "${abs(more).toInt()}"
        }
        return resources.getString(if (more >= 0) R.string.progress_amount_more else R.string.progress_amount_less, amount)
    }
}

data class ProgressState(val profile: Profile, val today: LocalDate, val activities: List<Activity>, val bests: List<BestEffort>) {
    /** Grouped once, off the main thread, so that the page only looks days up. */
    private val byDay = activities.groupBy { it.date }
    private val byId = activities.associateBy { it.id }

    /** The day of the first activity, where paging back ends. */
    val first: LocalDate = byDay.keys.minOrNull() ?: today

    fun within(from: LocalDate, until: LocalDate) =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= until }.flatMap { byDay[it].orEmpty() }.toList()

    fun activity(id: Long) = byId[id]
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(account: Account, activities: ActivityRepository) : ViewModel() {
    val state = today().flatMapLatest { today ->
        combine(account.profile.filterNotNull(), activities.activities, activities.bests) { profile, all, bests -> ProgressState(profile, today, all, bests) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
