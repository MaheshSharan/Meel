package app.meel.feature.account

import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.sensors.HeartRateSensor
import app.meel.core.sensors.NearbySensor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** Scanning costs a lot of battery, so it ends by itself. */
private val SCAN_TIME = 30.seconds

data class Search(val isRunning: Boolean = false, val found: List<NearbySensor> = emptyList(), val message: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HeartViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val sensor: HeartRateSensor,
    private val activities: ActivityRepository,
) : ViewModel() {
    val exists = sensor.exists
    val isOn get() = sensor.isOn
    val search = MutableStateFlow(Search())
    private var scan: Job? = null

    /** Null until it is read. */
    val profile = account.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setMaxHeartRate(bpm: Int?) = viewModelScope.launch {
        account.update { it.copy(maxHeartRate = bpm) }
        activities.refreshHeartZones()
    }

    /** The chosen sensor, or null. */
    val chosen = account.profile.map { me -> me?.heartSensor?.let { NearbySensor(it, me.heartSensorName ?: context.getString(R.string.account_heart_sensor)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The pulse right now, to see that the sensor works. */
    val pulse = chosen.map { it?.address }.distinctUntilChanged().flatMapLatest { if (it == null) flowOf(null) else sensor.readings(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), null)

    fun find() {
        scan?.cancel()
        search.value = Search(isRunning = true)
        scan = viewModelScope.launch {
            withTimeoutOrNull(SCAN_TIME) {
                sensor.nearby().catch {
                    Log.w("HeartViewModel", "Search failed: ${it.javaClass.simpleName}")
                    search.value = search.value.copy(message = context.getString(R.string.account_search_failed))
                }.collect { search.value = search.value.copy(found = it) }
            }
            val end = search.value
            search.value = end.copy(isRunning = false, message = end.message ?: context.getString(R.string.account_nothing_found).takeIf { end.found.isEmpty() })
        }
    }

    fun choose(found: NearbySensor) {
        scan?.cancel()
        search.value = Search()
        viewModelScope.launch { account.update { it.copy(heartSensor = found.address, heartSensorName = found.name) } }
    }

    fun forget() = viewModelScope.launch { account.update { it.copy(heartSensor = null, heartSensorName = null) } }
}
