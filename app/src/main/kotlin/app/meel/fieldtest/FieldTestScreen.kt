package app.meel.fieldtest

import android.Manifest
import android.app.Activity
import android.app.Application
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.RunJournal
import app.meel.core.data.StepRepository
import app.meel.core.map.MeelMap
import app.meel.core.sensors.FieldLog
import app.meel.core.sensors.PlayStepLog
import app.meel.core.sensors.RecordingService
import app.meel.core.sensors.StepSampler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Phase 0 only: collects real steps and runs so the engine is tuned on measured data. Replaced by the real app shell. */
@HiltViewModel
class FieldTestViewModel @Inject constructor(
    private val application: Application,
    private val journal: RunJournal,
    private val steps: StepRepository,
    private val sampler: StepSampler,
    private val playLog: PlayStepLog,
) : ViewModel() {
    private val today = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val ledgerSteps = steps.steps(today, tomorrow).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val sessions = journal.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playSteps = MutableStateFlow<Long?>(null)
    val message = MutableStateFlow("")

    /** Logs the exact counter against Google's log for the time since the last visit. */
    fun refresh(activity: Activity) = viewModelScope.launch {
        val previous = steps.latest()
        val current = sampler.sample() ?: return@launch
        if (!playLog.subscribe(activity)) return@launch
        playSteps.value = playLog.steps(today, current.atMillis)
        if (previous == null || previous.bootCount != current.bootCount) return@launch
        val minutes = (current.atMillis - previous.atMillis) / 60_000
        val logged = playLog.steps(previous.atMillis, current.atMillis)
        FieldLog.add(application, "since last visit: minutes=$minutes counter=${current.counter - previous.counter} google=$logged")
    }

    fun export() = viewModelScope.launch {
        val folder = File(application.getExternalFilesDir(null), "export").apply { mkdirs() }
        val samples = steps.samples(0, Long.MAX_VALUE).first()
        File(folder, "steps.csv").writeText(
            samples.joinToString("\n", "at,since_boot,boot,counter,zone\n") {
                "${it.atMillis},${it.sinceBootMillis},${it.bootCount},${it.counter},${it.zoneId}"
            },
        )
        sessions.value.forEach { session ->
            File(folder, "run-${session.id}.csv").writeText(
                journal.fixes(session.id).joinToString("\n", "at,elapsed_ns,lat,lon,acc,alt,alt_acc,msl,speed,speed_acc,bearing,steps\n") {
                    listOf(
                        it.atMillis, it.elapsedNanos, it.latitude, it.longitude, it.accuracyM, it.altitudeM, it.altitudeAccuracyM,
                        it.mslAltitudeM, it.speedMps, it.speedAccuracyMps, it.bearingDeg, it.stepCounter,
                    ).joinToString(",") { value -> value?.toString().orEmpty() }
                },
            )
        }
        message.value = "Exported ${samples.size} step samples, ${sessions.value.size} runs"
    }
}

@Composable
fun FieldTestScreen(model: FieldTestViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val activity = checkNotNull(LocalActivity.current)
    val ledger by model.ledgerSteps.collectAsStateWithLifecycle()
    val sessions by model.sessions.collectAsStateWithLifecycle()
    val play by model.playSteps.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val recording by RecordingService.state.collectAsStateWithLifecycle()
    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { model.refresh(activity) }

    LifecycleResumeEffect(Unit) {
        model.refresh(activity)
        onPauseOrDispose { }
    }
    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Meel field test", style = MaterialTheme.typography.headlineSmall)
            Text("Steps today: Meel $ledger, Google ${play ?: "none"}")
            Text("Runs saved: ${sessions.count { it.endedAtMillis != null }}")
            Text(
                recording?.let { "Recording: ${it.fixCount} fixes, within ${it.last?.accuracyM ?: "?"} m, step counter ${it.last?.stepCounter ?: "none"}" }
                    ?: "Not recording",
            )
            if (message.isNotEmpty()) Text(message)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { permissions.launch(fieldTestPermissions) }) { Text("Allow") }
                Button(onClick = { if (recording == null) RecordingService.start(context) else RecordingService.stop(context) }) {
                    Text(if (recording == null) "Start" else "Finish")
                }
                OutlinedButton(onClick = { model.export() }) { Text("Export") }
            }
            MeelMap(track = listOfNotNull(recording?.last), modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}

private val fieldTestPermissions = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.ACTIVITY_RECOGNITION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()
