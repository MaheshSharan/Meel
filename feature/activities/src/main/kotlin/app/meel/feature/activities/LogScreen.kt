package app.meel.feature.activities

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.Gpx
import app.meel.core.design.ActivityRow
import app.meel.core.design.Choice
import app.meel.core.design.EmptyState
import app.meel.core.design.Note
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject

private enum class Import { ADDED, UPDATED, FAILED }

data class LogState(val units: Units, val activities: List<Activity>)

@HiltViewModel
class LogViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    account: Account,
    private val repository: ActivityRepository,
) : ViewModel() {
    val state = combine(account.profile, repository.activities) { profile, all -> LogState(profile?.units ?: Units.METRIC, all) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val message = MutableStateFlow<String?>(null)

    fun import(files: List<Uri>) = viewModelScope.launch(Dispatchers.IO) {
        val results = files.map { uri ->
            try {
                val (activity, points) = checkNotNull(context.contentResolver.openInputStream(uri)).use(Gpx::read)
                if (repository.add(activity, points)) Import.ADDED else Import.UPDATED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // any broken file counts as not imported
                Log.w("LogViewModel", "GPX import failed: ${e.javaClass.simpleName}") // the message could quote the file
                Import.FAILED
            }
        }
        message.value = summary(results)
    }

    private fun summary(results: List<Import>): String {
        val added = results.count { it == Import.ADDED }
        val updated = results.count { it == Import.UPDATED }
        val failed = results.count { it == Import.FAILED }
        if (failed == results.size) return "No GPX track with times found"
        return listOfNotNull(
            "Imported $added".takeIf { added > 0 },
            "$updated updated".takeIf { updated > 0 },
            "$failed could not be read".takeIf { failed > 0 },
        ).joinToString(", ")
    }
}

/** Every activity, newest first, grouped by month. */
@Composable
fun LogScreen(onOpen: (Long) -> Unit, onAdd: () -> Unit, onStart: (isWalk: Boolean) -> Unit, model: LogViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<ActivityType?>(null) }
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) model.import(it) }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            model.message.value = null
        }
    }
    val log = state ?: return
    val months = log.activities.filter { filter == null || it.type == filter }.groupBy { YearMonth.from(it.date) }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text("Activity", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                RoundIcon(R.drawable.ic_download_simple, "Import GPX files", { picker.launch(arrayOf("*/*")) })
                RoundIcon(R.drawable.ic_plus, "Add by hand", onAdd)
            }
        }
        if (log.activities.isEmpty()) {
            item {
                EmptyState(
                    PandaPose.SLEEP, "Nothing here yet", "Record a run or walk and it lands here. You can also import GPX files from Strava or any watch.",
                    action = "Record the first one", onAction = { onStart(false) },
                )
            }
        } else {
            item {
                Choice(
                    listOf(null to "All", ActivityType.RUN to "Runs", ActivityType.WALK to "Walks"), filter, { filter = it }, Modifier.padding(top = 16.dp),
                )
            }
        }
        if (log.activities.isNotEmpty() && months.isEmpty()) {
            item {
                val isRun = filter == ActivityType.RUN
                EmptyState(
                    if (isRun) PandaPose.RUN else PandaPose.WAVE, if (isRun) "No runs recorded yet" else "No walks recorded yet",
                    if (isRun) "Your runs will show up here with distance, pace and laps." else "Your walks will show up here with distance, steps and route.",
                    action = if (isRun) "Start a run" else "Start a walk", onAction = { onStart(!isRun) },
                )
            }
        }
        months.forEach { (month, activities) ->
            item(key = month.toString()) {
                Row(Modifier.padding(top = 28.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Note("${Format.distance(activities.sumOf { it.distanceM }, log.units, 1)} ${Format.distanceUnit(log.units)}")
                }
            }
            items(activities, key = { it.id }) { ActivityRow(it, log.units, { onOpen(it.id) }) }
        }
    }
}
