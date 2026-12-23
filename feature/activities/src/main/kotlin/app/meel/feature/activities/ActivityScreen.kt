package app.meel.feature.activities

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.Gpx
import app.meel.core.data.outside
import app.meel.core.design.AreaChart
import app.meel.core.design.CardGrid
import app.meel.core.design.LapRow
import app.meel.core.design.MeelCard
import app.meel.core.design.MetricCard
import app.meel.core.design.Panda
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.Tag
import app.meel.core.design.card
import app.meel.core.map.MeelMap
import app.meel.core.map.Position
import app.meel.core.map.Terrain
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Lap
import app.meel.core.model.BestEffort
import app.meel.core.model.ClimbSource
import app.meel.core.model.Format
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
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val CHART_POINTS = 45

class ActivityState(
    val activity: Activity,
    val profile: Profile,
    val points: List<TrackPoint>,
    val bests: List<BestEffort>,
    val laps: List<Lap>,
) {
    val splits: List<Split> = Analysis.splits(points, profile.units.splitM)
    val track = points.map { Position(it.latitude, it.longitude) }
    val speeds = points.thinned { part -> part.map { it.speedMps }.average().toFloat() }
    val heights = points.filter { it.altitudeM != null }.thinned { part -> part.map { it.altitudeM!! }.average().toFloat() }

    private fun List<TrackPoint>.thinned(value: (List<TrackPoint>) -> Float) =
        if (isEmpty()) emptyList() else chunked((size / CHART_POINTS).coerceAtLeast(1)).map(value)
}

@HiltViewModel(assistedFactory = ActivityViewModel.Factory::class)
class ActivityViewModel @AssistedInject constructor(
    @Assisted private val id: Long,
    private val repository: ActivityRepository,
    private val account: Account,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: Long): ActivityViewModel
    }

    private val points = MutableStateFlow<List<TrackPoint>?>(null)
    private var laps = emptyList<Lap>()

    val state = combine(repository.activity(id), points, account.profile, repository.bests) { activity, track, profile, bests ->
        if (activity == null || track == null || profile == null) null
        else ActivityState(activity, profile, track, bests.filter { it.activityId == id }, laps)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            laps = repository.laps(id)
            val track = repository.points(id)
            points.value = track
            val activity = repository.activity(id).first() ?: return@launch
            if (track.size > 1 && activity.climbSource != ClimbSource.TERRAIN) {
                val altitudes = Terrain.altitudes(track.map { Position(it.latitude, it.longitude) }) ?: return@launch
                points.value = repository.applyTerrain(activity, track, altitudes)
            }
        }
    }

    fun rate(effort: Int) = viewModelScope.launch {
        repository.activity(id).first()?.let { repository.save(it.copy(effort = effort)) }
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        repository.delete(id)
        onDone()
    }

    fun exportGpx(context: Context) = viewModelScope.launch {
        val shown = state.value ?: return@launch
        val zones = account.zones.first()
        val file = withContext(Dispatchers.IO) {
            sharedFile(context, "meel-${shown.activity.date}.gpx").apply { writeText(Gpx.write(shown.activity, shown.points.outside(zones))) }
        }
        context.share(file, "application/gpx+xml")
    }
}

internal fun sharedFile(context: Context, name: String) = File(File(context.cacheDir, "shared").apply { mkdirs() }, name)

internal fun Context.share(file: File, type: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}

/** Everything about one activity. Also the first thing shown after a recording, then [isFresh]. */
@Composable
fun ActivityScreen(
    id: Long,
    isFresh: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    model: ActivityViewModel = hiltViewModel<ActivityViewModel, ActivityViewModel.Factory> { it.create(id) },
) {
    val context = LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()
    var isDeleting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            RoundIcon(if (isFresh) R.drawable.ic_x else R.drawable.ic_arrow_left, if (isFresh) "Close" else "Back", onBack)
            Spacer(Modifier.weight(1f))
            RoundIcon(R.drawable.ic_share_network, "Share", onShare)
            RoundIcon(R.drawable.ic_pencil_simple, "Edit", onEdit)
            RoundIcon(R.drawable.ic_trash, "Delete", { isDeleting = true })
        }
        state?.let { shown ->
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp),
            ) { Details(shown, isFresh, model::rate) { model.exportGpx(context) } }
            if (isFresh) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
                    MeelButton("Share", onShare, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_share_network)
                    MeelButton("Done", onBack, Modifier.weight(1f))
                }
            }
        }
    }
    if (isDeleting) {
        ConfirmDialog("Delete this activity?", "Its route, time and laps will be gone for good.", "Delete", { model.delete(onBack) }, { isDeleting = false })
    }
}

@Composable
private fun Details(state: ActivityState, isFresh: Boolean, onRate: (Int) -> Unit, onExport: () -> Unit) {
    val activity = state.activity
    val units = state.profile.units
    val started = Instant.ofEpochMilli(activity.startedAtMillis).atZone(ZoneId.of(activity.zoneId))
    Column(Modifier.fillMaxWidth().card()) {
        if (state.track.size > 1) MeelMap(state.track, Modifier.fillMaxWidth().height(230.dp), isInteractive = false)
        Column(Modifier.padding(18.dp)) {
            Text(activity.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Note(started.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)))
            if (activity.note.isNotEmpty()) Text(activity.note, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
    Praise(state, isFresh)
    CardGrid(facts(state).map { fact -> { MetricCard(fact.icon, fact.value, fact.label, Modifier.weight(1f), fact.unit) } })
    if (state.laps.isNotEmpty()) {
        MeelCard {
            CardTitle("Laps")
            state.laps.forEachIndexed { i, lap ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LapRow(lap, state.laps.getOrNull(i - 1))
            }
        }
    }
    MeelCard { Effort(activity.effort, onRate) }
    if (state.splits.isNotEmpty()) MeelCard { Splits(state) }
    if (state.speeds.size > 2) {
        MeelCard {
            CardTitle("Speed")
            AreaChart(state.speeds, "Speed over the activity", color = MaterialTheme.colorScheme.secondary)
        }
    }
    if (state.heights.size > 2) {
        MeelCard {
            CardTitle("Height")
            AreaChart(state.heights, "Height over the activity")
            val low = Format.climb(state.heights.min().toDouble(), units)
            val high = Format.climb(state.heights.max().toDouble(), units)
            val source = if (activity.climbSource == ClimbSource.TERRAIN) "Terrain data © Mapterhorn" else "From GPS, corrected once you are online"
            Note("$low to $high ${Format.climbUnit(units)}. $source", Modifier.padding(top = 8.dp))
        }
    }
    if (state.track.size > 1) MeelButton("Export GPX", onExport, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_export)
    Spacer(Modifier.height(4.dp))
}

private class Fact(@DrawableRes val icon: Int, val value: String, val unit: String?, val label: String)

private fun facts(state: ActivityState): List<Fact> = buildList {
    val activity = state.activity
    val units = state.profile.units
    add(Fact(R.drawable.ic_path, Format.distance(activity.distanceM, units), Format.distanceUnit(units), "Distance"))
    add(Fact(R.drawable.ic_timer, Format.duration(activity.movingMillis), null, "Moving time"))
    activity.steps?.let { add(Fact(R.drawable.ic_footprints, Format.count(it), null, "Steps")) }
    if (activity.distanceM > 0) {
        add(Fact(R.drawable.ic_gauge, Format.pace(activity.movingMillis, activity.distanceM, units), Format.paceUnit(units), "Average pace"))
    }
    if (activity.climbM != null) add(Fact(R.drawable.ic_trend_up, Format.climb(activity.climbM, units), Format.climbUnit(units), "Climb, estimate"))
    val steps = activity.steps
    if (steps != null && steps > 0 && activity.movingMillis > 60_000) {
        add(Fact(R.drawable.ic_lightning, "${steps * 60_000 / activity.movingMillis}", "/min", "Cadence"))
    }
    val weight = state.profile.weightKg
    if (weight != null && activity.distanceM > 0) {
        add(Fact(R.drawable.ic_fire, Format.count(Format.calories(activity.type, weight, activity.distanceM)), "kcal", "Energy, estimate"))
    }
    add(Fact(R.drawable.ic_calendar_blank, Format.duration(activity.endedAtMillis - activity.startedAtMillis), null, "Total time"))
}

/** Meelo's comment: a best, a finished distance, or an honest word when nobody moved. */
@Composable
private fun Praise(state: ActivityState, isFresh: Boolean) {
    val activity = state.activity
    val name = state.profile.name
    val best = state.bests.lastOrNull()
    if (activity.distanceM == 0.0) {
        PandaBanner("No distance this time", "You stayed in one place, so there is no route or map. Time and laps are saved.", PandaPose.STAND)
        return
    }
    if (best == null && !isFresh) return
    val race = listOf(42_195 to "MARATHON", 21_097 to "HALF MARATHON", 10_000 to "10K FINISHER", 5_000 to "5K FINISHER").firstOrNull { activity.distanceM >= it.first }?.second
    Row(Modifier.fillMaxWidth().card().padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Panda(PandaPose.CHEER, Modifier.width(118.dp), banner = if (best != null) race ?: "NEW BEST" else race)
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(if (activity.type == ActivityType.RUN) "Awesome run, $name!" else "Great walk, $name!", style = MaterialTheme.typography.titleMedium)
            Note("${Format.distance(activity.distanceM, state.profile.units)} ${Format.distanceUnit(state.profile.units)} in ${Format.duration(activity.movingMillis)}")
            if (best != null) Tag("Best ${Format.raceName(best.distanceM)}: ${Format.duration(best.movingMillis)}")
        }
    }
}

@Composable
private fun CardTitle(text: String) = Text(text, Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Effort(effort: Int?, onRate: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var level by remember(effort) { mutableFloatStateOf((effort ?: 5).toFloat()) }
    CardTitle("How did it feel?")
    Note(if (effort == null) "Slide to rate it" else "${level.roundToInt()} of 10, ${Format.effort(level.roundToInt()).lowercase()}")
    Slider(
        level, { level = it }, Modifier.semantics { contentDescription = "Effort from 1 to 10" }, valueRange = 1f..10f, steps = 8,
        onValueChangeFinished = { onRate(level.roundToInt()) },
        colors = SliderDefaults.colors(
            thumbColor = colors.primary, activeTrackColor = colors.primary, inactiveTrackColor = colors.surfaceContainerHighest,
            activeTickColor = colors.onPrimary, inactiveTickColor = colors.outline,
        ),
    )
}

/** Longer bar means faster. The quickest full split is blue. */
@Composable
private fun Splits(state: ActivityState) {
    val colors = MaterialTheme.colorScheme
    val units = state.profile.units
    val speeds = state.splits.map { it.distanceM / it.movingMillis.coerceAtLeast(1) }
    val top = speeds.max()
    val quickest = state.splits.filter { it.distanceM == units.splitM }.takeIf { it.size > 1 }?.minByOrNull { it.movingMillis }
    CardTitle("Splits")
    state.splits.forEachIndexed { i, split ->
        Row(
            Modifier.fillMaxWidth().height(40.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            val isWhole = split.distanceM == units.splitM
            Text(if (isWhole) "${split.index}" else Format.distance(split.distanceM, units, 1), Modifier.width(32.dp), style = MaterialTheme.typography.titleSmall)
            Box(Modifier.weight(1f).height(26.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth((speeds[i] / top).toFloat().coerceIn(0.06f, 1f)).clip(MaterialTheme.shapes.small)
                        .background(if (split == quickest) colors.secondary else colors.surfaceContainerHighest),
                )
            }
            Text(Format.pace(split.movingMillis, split.distanceM, units), Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            Text(
                "+${Format.climb(split.climbM, units)} ${Format.climbUnit(units)}", Modifier.width(56.dp), colors.onSurfaceVariant,
                textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
