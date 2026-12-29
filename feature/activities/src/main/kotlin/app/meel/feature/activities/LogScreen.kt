package app.meel.feature.activities

import app.meel.core.design.SearchBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import app.meel.feature.activities.R as Strings

internal class LogActions(
    val onOpen: (Long) -> Unit,
    val onAdd: () -> Unit,
    val onImport: () -> Unit,
    val onStart: (isWalk: Boolean) -> Unit,
    val onDismiss: () -> Unit,
)

/** Every activity, newest first, grouped by month. */
@Composable
fun LogScreen(
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onStart: (isWalk: Boolean) -> Unit,
    /** Asked from another screen to pick files to import. */
    isImportAsked: Boolean = false,
    onImportAsked: () -> Unit = {},
    model: LogViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val isImporting by model.isImporting.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) model.import(it) }
    LaunchedEffect(isImportAsked) {
        if (!isImportAsked) return@LaunchedEffect
        onImportAsked()
        picker.launch(arrayOf("*/*"))
    }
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
            item {
                val kinds = listOf(null to Strings.string.filter_all, ActivityType.RUN to Strings.string.filter_runs, ActivityType.WALK to Strings.string.filter_walks)
                Choice(kinds.map { (kind, name) -> kind to stringResource(name) }, filter, { filter = it }, Modifier.padding(top = 16.dp))
            }
            item { SearchBox(search, stringResource(Strings.string.log_search), Modifier.padding(top = 12.dp)) }
            if (months.isEmpty()) {
                item {
                    if (query.isBlank()) NoneOfKind(filter == ActivityType.RUN, actions.onStart) else Note(stringResource(Strings.string.log_no_match), Modifier.padding(top = 24.dp, start = 4.dp))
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
@Composable
private fun moment(activity: Activity): String {
    val started = Instant.ofEpochMilli(activity.startedAtMillis).atZone(ZoneId.of(activity.zoneId))
    val day = started.format(DateTimeFormatter.ofPattern("EEE d"))
    return stringResource(Strings.string.log_moment, day, started.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
}

@Composable
private fun Header(isImporting: Boolean, actions: LogActions) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(stringResource(Strings.string.log_title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        if (isImporting) {
            val importing = stringResource(Strings.string.log_importing)
            Box(Modifier.size(48.dp).semantics { contentDescription = importing }, Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            }
        } else {
            RoundIcon(R.drawable.ic_download_simple, stringResource(Strings.string.log_import), actions.onImport)
        }
        RoundIcon(R.drawable.ic_plus, stringResource(Strings.string.log_add), actions.onAdd)
    }
}

@Composable
private fun Result(message: String, onDismiss: () -> Unit) {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().card().padding(start = 16.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleSmall)
        RoundIcon(R.drawable.ic_x, stringResource(Strings.string.log_dismiss), onDismiss)
    }
}

@Composable
private fun Nothing(isImporting: Boolean, actions: LogActions) {
    EmptyState(
        PandaPose.SLEEP, stringResource(Strings.string.empty_title), stringResource(Strings.string.log_empty_text),
        action = stringResource(Strings.string.log_record_first), onAction = { actions.onStart(false) },
    )
    MeelButton(stringResource(Strings.string.log_import), actions.onImport, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_download_simple, isEnabled = !isImporting)
}

@Composable
private fun NoneOfKind(isRun: Boolean, onStart: (isWalk: Boolean) -> Unit) {
    EmptyState(
        if (isRun) PandaPose.RUN else PandaPose.WAVE, stringResource(if (isRun) Strings.string.log_no_runs else Strings.string.log_no_walks),
        stringResource(if (isRun) Strings.string.log_no_runs_text else Strings.string.log_no_walks_text),
        action = stringResource(if (isRun) Strings.string.log_start_run else Strings.string.log_start_walk), onAction = { onStart(!isRun) },
    )
}

@Composable
private fun MonthHeader(month: YearMonth, activities: List<Activity>, units: Units) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp, start = 4.dp, end = 4.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleLarge)
        val count = pluralStringResource(Strings.plurals.log_month_count, activities.size, activities.size)
        val distance = stringResource(Strings.string.value_unit, Format.distance(activities.sumOf { it.distanceM }, units, 1), Format.distanceUnit(units))
        Note(stringResource(Strings.string.log_month_line, count, distance, Format.hoursMinutes(activities.sumOf { it.movingMillis })))
    }
}
