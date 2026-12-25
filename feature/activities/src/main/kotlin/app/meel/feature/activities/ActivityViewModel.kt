package app.meel.feature.activities

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.Gpx
import app.meel.core.data.RouteRepository
import app.meel.core.data.outside
import app.meel.core.map.MapContent
import app.meel.core.map.Terrain
import app.meel.core.map.distanceMarks
import app.meel.core.map.paceSteps
import app.meel.core.model.Activity
import app.meel.core.model.BestEffort
import app.meel.core.model.ClimbSource
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Position
import app.meel.core.model.Profile
import app.meel.core.model.Split
import app.meel.core.model.TrackPoint
import app.meel.core.tracking.Analysis
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "Activity"
private const val CHART_POINTS = 45

/** What was measured along the way, prepared once for the map and the charts. */
class Trace(val points: List<TrackPoint>, val heart: List<HeartSample>, val laps: List<Lap>) {
    val track = points.map { Position(it.latitude, it.longitude) }
    val paces = paceSteps(points)
    val speeds = points.thinned { part -> part.map { it.speedMps }.average().toFloat() }
    val heights = points.filter { it.altitudeM != null }.thinned { part -> part.map { it.altitudeM!! }.average().toFloat() }
    val beats = heart.thinned { part -> part.map { it.bpm }.average().toFloat() }

    private fun <T> List<T>.thinned(value: (List<T>) -> Float) =
        if (isEmpty()) emptyList() else chunked((size / CHART_POINTS).coerceAtLeast(1)).map(value)
}

class ActivityState(
    val activity: Activity,
    val profile: Profile,
    val trace: Trace,
    val bests: List<BestEffort>,
    /** The way is kept as a route to follow. */
    val isRouteSaved: Boolean,
) {
    val hasMap = trace.track.size > 1
    val splits: List<Split> = Analysis.splits(trace.points, profile.units.splitM)
    val map = MapContent(trace.track, trace.paces, distanceMarks(trace.points, profile.units), isFinished = true)
}

@HiltViewModel(assistedFactory = ActivityViewModel.Factory::class)
class ActivityViewModel @AssistedInject constructor(
    @Assisted private val id: Long,
    private val repository: ActivityRepository,
    private val routes: RouteRepository,
    private val account: Account,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: Long): ActivityViewModel
    }

    private val trace = MutableStateFlow<Trace?>(null)

    val state = combine(repository.activity(id), trace, account.profile, repository.bests, routes.routes) { activity, trace, profile, bests, saved ->
        if (activity == null || trace == null || profile == null) null
        else ActivityState(activity, profile, trace, bests.filter { it.activityId == id }, saved.any { it.id == id })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Earlier activities along the same way, newest first. Found after the page shows, because it compares many routes. */
    val matches = MutableStateFlow<List<Activity>>(emptyList())

    init {
        viewModelScope.launch {
            show(repository.points(id), repository.heart(id), repository.laps(id))
            matches.value = repository.matches(id)
        }
        viewModelScope.launch { correctHeights() }
    }

    private suspend fun show(points: List<TrackPoint>, heart: List<HeartSample>, laps: List<Lap>) {
        trace.value = withContext(Dispatchers.Default) { Trace(points, heart, laps) }
    }

    /** Swaps GPS heights for terrain heights once there is a network. */
    private suspend fun correctHeights() {
        val shown = trace.first { it != null } ?: return
        val activity = repository.activity(id).first() ?: return
        if (shown.track.size < 2 || activity.climbSource == ClimbSource.TERRAIN) return
        val altitudes = Terrain.altitudes(shown.track) ?: return
        show(repository.applyTerrain(id, shown.points, altitudes), shown.heart, shown.laps)
    }

    fun rate(effort: Int) = viewModelScope.launch {
        repository.activity(id).first()?.let { repository.save(it.copy(effort = effort)) }
    }

    fun toggleRoute() = viewModelScope.launch {
        val shown = state.value ?: return@launch
        if (shown.isRouteSaved) routes.delete(id) else routes.save(id, shown.activity.title, shown.trace.points)
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        repository.delete(id)
        onDone()
    }

    fun exportGpx(context: Context) = viewModelScope.launch {
        val shown = state.value ?: return@launch
        val zones = account.zones.first()
        try {
            val file = withContext(Dispatchers.IO) {
                sharedFile(context, "meel-${shown.activity.date}.gpx").apply { writeText(Gpx.write(shown.activity, shown.trace.points.outside(zones))) }
            }
            context.share(file, "application/gpx+xml")
        } catch (e: IOException) {
            Log.w(TAG, "Export failed: ${e.javaClass.simpleName}")
            Toast.makeText(context, "The file could not be written", Toast.LENGTH_LONG).show()
        }
    }
}
