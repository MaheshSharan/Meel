package app.meel.feature.record

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.RouteRepository
import app.meel.core.model.Intervals
import app.meel.core.model.Plan
import app.meel.core.model.Units
import app.meel.core.sensors.LocationSource
import app.meel.core.sensors.ServiceLocation
import app.meel.core.sensors.gpsExpiresIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.Serializable
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ASKED_LOCATION = "askedLocation"

enum class Goal { OPEN, DISTANCE, TIME, INTERVALS }

/** What the person is choosing before the start. Distances are in halves of a kilometre or mile, so the buttons land on round numbers. */
data class Draft(
    val goal: Goal = Goal.OPEN,
    val halves: Int = 10,
    val minutes: Int = 30,
    val repeats: Int = 6,
    val work: Work = Work.M400,
    val restSeconds: Int = 90,
    val warmUpMinutes: Int = 5,
    val routeId: Long? = null,
) : Serializable {
    fun toPlan(units: Units): Plan = Plan(
        targetM = (halves * units.splitM / 2).takeIf { goal == Goal.DISTANCE },
        targetMillis = (minutes * 60_000L).takeIf { goal == Goal.TIME },
        intervals = Intervals(repeats, work.meters, work.millis, restSeconds * 1_000L, warmUpMinutes * 60_000L).takeIf { goal == Goal.INTERVALS },
        routeId = routeId,
    )
}

enum class Work(@StringRes val label: Int, val meters: Double? = null, val millis: Long? = null) {
    M200(R.string.record_work_200_m, 200.0), M400(R.string.record_work_400_m, 400.0), M800(R.string.record_work_800_m, 800.0), KM1(R.string.record_work_1_km, 1_000.0),
    MIN1(R.string.record_work_1_min, millis = 60_000), MIN2(R.string.record_work_2_min, millis = 120_000), MIN4(R.string.record_work_4_min, millis = 240_000)
}

class ReadyFix(val latitude: Double, val longitude: Double, val accuracyM: Float, val elapsedNanos: Long)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReadyViewModel @Inject constructor(
    @ApplicationContext context: Context,
    saved: SavedStateHandle,
    location: LocationSource,
    serviceLocation: Optional<ServiceLocation>,
    private val account: Account,
    private val repository: RouteRepository,
) : ViewModel() {
    private val asked = context.getSharedPreferences("ready", Context.MODE_PRIVATE)
    private val isAllowed = MutableStateFlow(false)

    /** Positions come from Google Play services, which the location question has to say. */
    val hasPlayServices = serviceLocation.isPresent

    val here = isAllowed.flatMapLatest { if (it) location.positions else emptyFlow() }
        .map { ReadyFix(it.latitude, it.longitude, it.accuracy, it.elapsedRealtimeNanos) }
        .catch { Log.w("ReadyViewModel", "No position: ${it.javaClass.simpleName}") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), null)

    /** No new position for a while, so the accuracy of the last one says nothing any more. */
    val isGpsLost = here.transformLatest { fix ->
        emit(false)
        if (fix == null) return@transformLatest
        delay(gpsExpiresIn(fix.elapsedNanos, SystemClock.elapsedRealtime()))
        emit(true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), false)

    val units = account.profile.map { it?.units ?: Units.METRIC }.stateIn(viewModelScope, SharingStarted.Eagerly, Units.METRIC)
    val hasVoice = account.profile.map { it?.hasVoice == true }.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    /** Kept when Android closes the app during a look at another one, so the run still gets its target. */
    val draft = saved.getMutableStateFlow("draft", Draft())
    val routes = repository.routes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The picked route, to show it on the map before the start. */
    val way = draft.map { it.routeId }.distinctUntilChanged().mapLatest { id -> id?.let { repository.way(it) }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun change(change: (Draft) -> Draft) = draft.update(change)

    fun deleteRoute(id: Long) {
        change { if (it.routeId == id) it.copy(routeId = null) else it }
        viewModelScope.launch { repository.delete(id) }
    }

    fun switchVoice() = viewModelScope.launch { account.update { it.copy(hasVoice = !it.hasVoice) } }

    /** True the first time only. After that the dialog comes when the person taps for it, not on each visit. */
    fun takeFirstAsk(): Boolean {
        if (asked.getBoolean(ASKED_LOCATION, false)) return false
        asked.edit().putBoolean(ASKED_LOCATION, true).apply()
        return true
    }

    fun onPermission(isGranted: Boolean) {
        isAllowed.value = isGranted
    }
}
