package app.meel.feature.activities

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ActivityRow
import app.meel.core.design.ButtonKind
import app.meel.core.design.Choice
import app.meel.core.design.EmptyState
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.card
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal class LogActions(
    val onOpen: (Long) -> Unit,
    val onAdd: () -> Unit,
    val onImport: () -> Unit,
    val onStart: (isWalk: Boolean) -> Unit,
    val onDismiss: () -> Unit,
)

/** Every activity, newest first, grouped by month. */
@Composable
fun LogScreen(onOpen: (Long) -> Unit, onAdd: () -> Unit, onStart: (isWalk: Boolean) -> Unit, model: LogViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val isImporting by model.isImporting.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) model.import(it) }
    val actions = LogActions(onOpen, onAdd, { picker.launch(arrayOf("*/*")) }, onStart) { model.message.value = null }
    state?.let { LogPage(it, isImporting, message, actions) }
}

@Composable
internal fun LogPage(log: LogState, isImporting: Boolean, message: String?, actions: LogActions) {
    var filter by rememberSaveable { mutableStateOf<ActivityType?>(null) }
    val search = rememberTextFieldState()
    val query = search.text.toString()
    val months = log.activities.matching(filter, query).groupBy { YearMonth.from(it.date) }
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        item { Header(isImporting, actions) }
        message?.let { item { Result(it, actions.onDismiss) } }
        if (log.activities.isEmpty()) {
            item { Nothing(isImporting, actions) }
        } else {
            item { Choice(listOf(null to "All", ActivityType.RUN to "Runs", ActivityType.WALK to "Walks"), filter, { filter = it }, Modifier.padding(top = 16.dp)) }
            item { Field(search, "Search title or note", Modifier.padding(top = 12.dp)) }
            if (months.isEmpty()) {
                item {
                    if (query.isBlank()) NoneOfKind(filter == ActivityType.RUN, actions.onStart) else Note("Nothing matches.", Modifier.padding(top = 24.dp, start = 4.dp))
                }
            }
        }
        months.forEach { (month, activities) ->
            item(key = month.toString()) { MonthHeader(month, activities, log.units) }
            items(activities, key = { it.id }) {
                ActivityRow(it, log.units, { actions.onOpen(it.id) }, Modifier.padding(bottom = 10.dp).card().padding(horizontal = 14.dp), moment(it))
            }
        }
    }
}

/** "Tue 12, 6:40 AM". */
private fun moment(activity: Activity): String {
    val started = Instant.ofEpochMilli(activity.startedAtMillis).atZone(ZoneId.of(activity.zoneId))
    return "${started.format(DateTimeFormatter.ofPattern("EEE d"))}, ${started.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))}"
}

@Composable
private fun Header(isImporting: Boolean, actions: LogActions) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text("Activity", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        if (isImporting) {
            Box(Modifier.size(48.dp).semantics { contentDescription = "Importing" }, Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            }
        } else {
            RoundIcon(R.drawable.ic_download_simple, "Import activity files", actions.onImport)
        }
        RoundIcon(R.drawable.ic_plus, "Add by hand", actions.onAdd)
    }
}

@Composable
private fun Result(message: String, onDismiss: () -> Unit) {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().card().padding(start = 16.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleSmall)
        RoundIcon(R.drawable.ic_x, "Dismiss", onDismiss)
    }
}

@Composable
private fun Nothing(isImporting: Boolean, actions: LogActions) {
    EmptyState(
        PandaPose.SLEEP, "Nothing here yet", "Record a run or walk and it lands here. You can also import GPX, TCX or FIT files from Strava or any watch.",
        action = "Record the first one", onAction = { actions.onStart(false) },
    )
    MeelButton("Import activity files", actions.onImport, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_download_simple, isEnabled = !isImporting)
}

@Composable
private fun NoneOfKind(isRun: Boolean, onStart: (isWalk: Boolean) -> Unit) {
    EmptyState(
        if (isRun) PandaPose.RUN else PandaPose.WAVE, if (isRun) "No runs recorded yet" else "No walks recorded yet",
        if (isRun) "Your runs will show up here with distance, pace and laps." else "Your walks will show up here with distance, steps and route.",
        action = if (isRun) "Start a run" else "Start a walk", onAction = { onStart(!isRun) },
    )
}

@Composable
private fun MonthHeader(month: YearMonth, activities: List<Activity>, units: Units) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp, start = 4.dp, end = 4.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleLarge)
        val count = "${activities.size} ${if (activities.size == 1) "activity" else "activities"}"
        val distance = "${Format.distance(activities.sumOf { it.distanceM }, units, 1)} ${Format.distanceUnit(units)}"
        Note("$count · $distance · ${Format.hoursMinutes(activities.sumOf { it.movingMillis })}")
    }
}
