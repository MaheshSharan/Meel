package app.meel.feature.account

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.map.MapArea
import app.meel.core.map.OfflineArea
import app.meel.core.model.Position
import app.meel.core.sensors.LocationSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "OfflineMaps"

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OfflineViewModel @Inject constructor(private val downloads: OfflineDownloads, location: LocationSource) : ViewModel() {
    private val isAllowed = MutableStateFlow(false)

    val state = downloads.state.asStateFlow()

    /** Where the map for choosing an area starts. */
    val here = isAllowed.flatMapLatest { if (it) location.positions.take(1) else emptyFlow() }
        .map { Position(it.latitude, it.longitude) }
        .catch { Log.w(TAG, "No position: ${it.javaClass.simpleName}") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), null)

    init {
        viewModelScope.launch { downloads.refresh() }
    }

    fun onLocation(isGranted: Boolean) {
        isAllowed.value = isGranted
    }

    fun save(name: String, area: MapArea) = downloads.save(name, area)

    fun resume(area: OfflineArea) = downloads.resume(area)

    fun cancel() = downloads.cancel()

    fun delete(area: OfflineArea) = viewModelScope.launch { downloads.delete(area) }

    override fun onCleared() = downloads.dismiss()
}
