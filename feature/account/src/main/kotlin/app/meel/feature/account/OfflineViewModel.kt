package app.meel.feature.account

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.map.Download
import app.meel.core.map.MapArea
import app.meel.core.map.OfflineArea
import app.meel.core.map.OfflineMaps
import app.meel.core.model.Position
import app.meel.core.sensors.LocationSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private const val TAG = "OfflineMaps"

data class OfflineState(
    /** Null until the saved areas have been read. */
    val areas: List<OfflineArea>? = null,
    /** Share of the running download, 0 to 1. */
    val progress: Float? = null,
    val message: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OfflineViewModel @Inject constructor(@ApplicationContext context: Context, location: LocationSource) : ViewModel() {
    private val maps = OfflineMaps(context)
    private val isAllowed = MutableStateFlow(false)
    private var download: Job? = null

    val state = MutableStateFlow(OfflineState())

    /** Where the map for choosing an area starts. */
    val here = isAllowed.flatMapLatest { if (it) location.positions.take(1) else emptyFlow() }
        .map { Position(it.latitude, it.longitude) }
        .catch { Log.w(TAG, "No position: ${it.javaClass.simpleName}") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), null)

    init {
        viewModelScope.launch { refresh() }
    }

    fun onLocation(isGranted: Boolean) {
        isAllowed.value = isGranted
    }

    fun save(name: String, area: MapArea) {
        if (download?.isActive == true) return
        state.value = state.value.copy(progress = 0f, message = null)
        download = viewModelScope.launch {
            maps.download(name, area).onCompletion { state.value = state.value.copy(progress = null) }.collect { step ->
                state.value = when (step) {
                    is Download.Running -> state.value.copy(progress = step.share)
                    Download.Done -> state.value.copy(message = "$name is saved")
                    Download.TooLarge -> state.value.copy(message = "That area is too large. Zoom in and try again.")
                    Download.Failed -> state.value.copy(message = "The area could not be saved")
                }
            }
            refresh()
        }
    }

    /** What was loaded so far is removed. */
    fun cancel() {
        download?.cancel()
    }

    fun delete(area: OfflineArea) = viewModelScope.launch {
        try {
            maps.delete(area.group)
        } catch (e: IOException) {
            Log.w(TAG, "Area not removed: ${e.javaClass.simpleName}")
            state.value = state.value.copy(message = "${area.name} could not be removed")
        }
        refresh()
    }

    private suspend fun refresh() {
        try {
            state.value = state.value.copy(areas = maps.areas())
        } catch (e: IOException) {
            Log.w(TAG, "Areas not read: ${e.javaClass.simpleName}")
            state.value = state.value.copy(areas = emptyList(), message = "Saved areas could not be read")
        }
    }
}
