package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Fades
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.feature.activities.R as Strings
import app.meel.core.design.RoundIcon
import app.meel.core.design.pressable
import app.meel.core.map.MeelMap
import app.meel.core.model.Activity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal class ActivityActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onShare: () -> Unit,
    val onMap: () -> Unit,
    val onOpen: (Long) -> Unit,
    val onDelete: () -> Unit,
    val onRate: (Int) -> Unit,
    val onKeepRoute: () -> Unit,
    val onExport: () -> Unit,
    val onCut: () -> Unit,
)

/** Everything about one activity. Also the first thing shown after a recording, then [isFresh]. */
@Composable
fun ActivityScreen(
    id: Long,
    isFresh: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onMap: () -> Unit,
    onOpen: (Long) -> Unit,
    /** Another activity took the place of this one. */
    onReplaced: (Long) -> Unit,
    model: ActivityViewModel = hiltViewModel<ActivityViewModel, ActivityViewModel.Factory> { it.create(id) },
) {
    val context = LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()
    val matches by model.matches.collectAsStateWithLifecycle()
    var isDeleting by remember { mutableStateOf(false) }
    var isCutting by rememberSaveable { mutableStateOf(false) }
    val replacement by model.replacement.collectAsStateWithLifecycle()
    LaunchedEffect(replacement) { replacement?.let(onReplaced) }
    val isMissing by model.isMissing.collectAsStateWithLifecycle()
    // Also how the screen closes after a delete.
    LaunchedEffect(isMissing) { if (isMissing) onBack() }
    val actions = ActivityActions(
        onBack, onEdit, onShare, onMap, onOpen, onDelete = { isDeleting = true },
        onRate = { model.rate(it) }, onKeepRoute = { model.toggleRoute() }, onExport = { model.exportGpx(context) },
        onCut = { isCutting = true },
    )
    val shown = state
    if (isCutting && shown != null) {
        CutScreen(shown, { isCutting = false }) { model.cut(context.applicationContext, it) }
        return
    }
    ActivityPage(shown, matches, isFresh, actions)
    if (isDeleting) {
        val text = listOfNotNull(
            stringResource(Strings.string.activity_delete_text),
            stringResource(Strings.string.activity_delete_keeps_route).takeIf { state?.isRouteSaved == true },
        ).joinToString(" ")
        ConfirmDialog(stringResource(Strings.string.activity_delete_title), text, stringResource(Strings.string.activity_delete), { model.delete() }, { isDeleting = false })
    }
}

@Composable
internal fun ActivityPage(state: ActivityState?, matches: List<Activity>, isFresh: Boolean, actions: ActivityActions) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    if (state.hasMap) MapHeader(state, actions.onMap) else Spacer(Modifier.statusBarsPadding().height(72.dp))
                    Body(state, matches, isFresh, actions)
                    if (!isFresh) Spacer(Modifier.navigationBarsPadding())
                }
            }
            TopBar(isFresh, state != null, actions)
        }
        if (isFresh && state != null) {
            Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
                MeelButton(stringResource(Strings.string.activity_share), actions.onShare, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_share_network)
                MeelButton(stringResource(Strings.string.activity_done), actions.onBack, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TopBar(isFresh: Boolean, isLoaded: Boolean, actions: ActivityActions) {
    val fill = MaterialTheme.colorScheme.surfaceContainerLow
    // Keeps the buttons and the clock of the phone readable over whatever scrolls below.
    Row(Modifier.fillMaxWidth().background(Fades.veil).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        RoundIcon(if (isFresh) R.drawable.ic_x else R.drawable.ic_arrow_left, stringResource(if (isFresh) Strings.string.activity_close else Strings.string.back), actions.onBack, fill = fill)
        Spacer(Modifier.weight(1f))
        if (!isLoaded) return@Row
        RoundIcon(R.drawable.ic_share_network, stringResource(Strings.string.activity_share), actions.onShare, fill = fill)
        RoundIcon(R.drawable.ic_pencil_simple, stringResource(Strings.string.activity_edit), actions.onEdit, fill = fill)
        RoundIcon(R.drawable.ic_trash, stringResource(Strings.string.activity_delete), actions.onDelete, fill = fill)
    }
}

/** How far the fade into the page reaches up the map. The credits of the map start above it. */
private val MapFade = 40.dp

/** The strip at the foot of the map with its credits and info button, which the tap to open the map leaves free. */
private val MapCredits = 96.dp

/** The route in pace colours, running into the page below. A tap opens the big map. */
@Composable
private fun MapHeader(state: ActivityState, onMap: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(400.dp)) {
        MeelMap(state.map, Modifier.fillMaxSize(), topInset = 72.dp, bottomInset = MapFade, isInteractive = false)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(MapFade).background(Fades.floor))
        Box(Modifier.fillMaxSize().padding(bottom = MapCredits).pressable(onClick = onMap).clearAndSetSemantics {})
        RoundIcon(
            R.drawable.ic_arrows_out, stringResource(Strings.string.activity_open_map), onMap, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp),
            fill = MaterialTheme.colorScheme.surfaceContainerLow,
        )
    }
}

@Composable
private fun Body(state: ActivityState, matches: List<Activity>, isFresh: Boolean, actions: ActivityActions) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
        Title(state.activity)
        Praise(state, isFresh)
        Facts(state)
        state.activity.heartZones?.takeIf { it.total > 0 }?.let { ZoneTimes(it) }
        if (matches.isNotEmpty()) SameWay(state, matches, actions.onOpen)
        if (state.trace.laps.isNotEmpty()) Laps(state.trace.laps)
        Effort(state.activity.effort, actions.onRate)
        ShoeCard(state.activity.id, state.activity.shoeId)
        if (state.splits.isNotEmpty()) Splits(state)
        TraceCharts(state)
        if (state.hasMap) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MeelButton(stringResource(if (state.isRouteSaved) Strings.string.activity_forget_route else Strings.string.activity_save_route), actions.onKeepRoute, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_bookmark_simple)
                MeelButton(stringResource(Strings.string.activity_export), actions.onExport, Modifier.weight(1f), ButtonKind.SECONDARY, R.drawable.ic_export)
            }
            MeelButton(stringResource(Strings.string.cut_open), actions.onCut, kind = ButtonKind.SECONDARY)
        }
    }
}

@Composable
private fun Title(activity: Activity) {
    val started = Instant.ofEpochMilli(activity.startedAtMillis).atZone(ZoneId.of(activity.zoneId))
    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(activity.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Note(started.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)))
        if (activity.note.isNotEmpty()) Text(activity.note, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
