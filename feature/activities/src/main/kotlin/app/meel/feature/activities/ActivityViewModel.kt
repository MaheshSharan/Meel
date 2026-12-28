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
import app.meel.core.model.Activity
import app.meel.core.model.BestEffort
import app.meel.core.model.Cut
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "Activity"

class ActivityState(
    val activity: Activity,
    val profile: Profile,
    val trace: Trace,
    val bests: List<BestEffort>,
    /** The way is kept as a route to follow. */
    val isRouteSaved: Boolean,
) {
    val hasMap = trace.track.size > 1
    /** One kilometre or mile, or several on a very long way. */
    val splitM = Analysis.splitLength(trace.lengthM, profile.units.splitM)
    val splits: List<Split> = Analysis.splits(trace.points, splitM, activity.climbSource)
    val map = MapContent(trace.track, trace.paces, distanceMarks(trace.points, profile.units), isFinished = true)
}

/** These activities as they are now in [all], without those deleted since. */
internal fun List<Activity>.asStillThere(all: List<Activity>): List<Activity> {
    val now = all.associateBy { it.id }
    return mapNotNull { now[it.id] }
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

    /** Set while a cut puts new activities in the place of this one, which is then not missing. */
    private val isCutting = MutableStateFlow(false)

    /** The activity that took this one's place after a cut, the first of them when there are several. */
    val replacement = MutableStateFlow<Long?>(null)

    /** True once the activity is gone, after deleting it or when it never existed. */
    val isMissing = combine(repository.activity(id), isCutting) { activity, isCutting -> activity == null && !isCutting }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val found = MutableStateFlow<List<Activity>>(emptyList())

    /** Earlier activities along the same way, newest first. Found after the page shows, because it compares many routes. */
    val matches = combine(found, repository.activities) { found, all -> found.asStillThere(all) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            show(repository.points(id), repository.heart(id), repository.laps(id))
            found.value = repository.matches(id)
        }
        viewModelScope.launch { correctHeights() }
    }

    private suspend fun show(points: List<TrackPoint>, heart: List<HeartSample>, laps: List<Lap>) {
        trace.value = withContext(Dispatchers.Default) { Trace(points, heart, laps) }
    }

    /** Swaps GPS heights, or missing ones, for terrain heights once there is a network. */
    private suspend fun correctHeights() {
        val shown = trace.first { it != null } ?: return
        val activity = repository.activity(id).first() ?: return
        if (shown.track.size < 2 || !activity.climbSource.takesTerrain) return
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

    fun cut(context: Context, cut: Cut) = viewModelScope.launch {
        isCutting.value = true
        val made = repository.cut(id, cut)
        replacement.value = made.firstOrNull()
        if (made.isEmpty()) {
            isCutting.value = false
            Toast.makeText(context, R.string.cut_failed, Toast.LENGTH_LONG).show()
        }
    }

    fun delete() = viewModelScope.launch { repository.delete(id) }

    fun exportGpx(context: Context) = viewModelScope.launch {
        val shown = state.value ?: return@launch
        val zones = account.zones.first()
        if (withContext(Dispatchers.Default) { shown.trace.points.outside(zones).isEmpty() }) {
            Toast.makeText(context, "Your privacy zones cover this whole route, so there is nothing to export", Toast.LENGTH_LONG).show()
            return@launch
        }
        try {
            val file = withContext(Dispatchers.IO) {
                sharedFile(context, "meel-${shown.activity.date}.gpx").apply { writeText(Gpx.write(shown.activity, shown.trace.points, zones)) }
            }
            context.share(file, "application/gpx+xml")
        } catch (e: IOException) {
            Log.w(TAG, "Export failed: ${e.javaClass.simpleName}")
            Toast.makeText(context, "The file could not be written", Toast.LENGTH_LONG).show()
        }
    }
}
