package app.meel.feature.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.data.BackupResult
import app.meel.core.data.BackupStep
import app.meel.core.data.BackupWork
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.rememberSecretState
import java.time.LocalDate

@Composable
internal fun BackupPage(model: AccountViewModel, onBack: () -> Unit, exporter: ExportViewModel = hiltViewModel(), onRestore: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val work by model.backupWork.collectAsStateWithLifecycle()
    val export by exporter.state.collectAsStateWithLifecycle()
    val exportTarget = rememberLauncherForActivityResult(CreateDocument("application/zip")) { if (it != null) exporter.export(it) }
    // Kept with the page, so a result from while it was closed shows once when it is opened.
    var result by rememberSaveable { mutableStateOf<BackupResult?>(null) }
    LaunchedEffect(work) {
        if (work.isRunning) result = null
        work.result?.let {
            result = it
            model.backupResultSeen()
        }
    }
    val password = rememberSecretState()
    val repeated = rememberSecretState()
    val isSame = password.text.toString() == repeated.text.toString()
    val target = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { if (it != null) model.backUp(it, password.text.toString()) }
    Page("Backup and restore", onBack = onBack) {
        Note("One file with your account, activities, routes and steps. It is encrypted with the password you set here. Without that password nobody can open it, not even you.")
        MeelCard(Modifier.padding(top = 16.dp)) {
            CardTitle("Make a backup", Modifier.padding(bottom = 12.dp))
            Field(password, "Backup password", hint = "At least $SHORTEST_PASSWORD characters. Write it down.", isPassword = true)
            // A typo here would make a backup that nobody can open.
            Field(repeated, "Repeat password", error = "The passwords differ".takeIf { repeated.text.isNotEmpty() && !isSame }, isPassword = true)
            Problem(message ?: result?.problem)
            Done(result?.done)
            BackupProgress(work)
            MeelButton(
                "Save backup", { target.launch("meel-${LocalDate.now()}.meel") }, icon = R.drawable.ic_download_simple,
                isEnabled = password.text.length >= SHORTEST_PASSWORD && isSame, isBusy = isBusy || work.isRunning,
            )
        }
        MeelButton("Restore from a file", onRestore, Modifier.padding(top = 14.dp), ButtonKind.SECONDARY, R.drawable.ic_upload_simple, isEnabled = !isBusy && !work.isRunning)
        MeelCard(Modifier.padding(top = 16.dp)) {
            CardTitle("Export as GPX", Modifier.padding(bottom = 12.dp))
            Note("A zip with one file for each activity that has a route, for other apps. It is not encrypted, and privacy zones are cut out. It is no backup.")
            export.message?.let { Text(it, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall) }
            MeelButton(
                "Export all activities", { exportTarget.launch("meel-gpx-${LocalDate.now()}.zip") }, Modifier.padding(top = 12.dp), ButtonKind.SECONDARY,
                R.drawable.ic_export, isBusy = export.isRunning,
            )
        }
    }
}

/** What a running task is doing and how far it is. */
@Composable
internal fun BackupProgress(work: BackupWork) {
    val step = work.step ?: return
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val label = stringResource(step.label)
        Text(work.percent?.let { "$label · $it%" } ?: label, style = MaterialTheme.typography.titleSmall)
        work.percent?.let { ProgressTrack(it / 100f, Modifier.padding(top = 8.dp)) }
        // Reading a file for the restore question is given up when the page goes, so it makes no promise.
        if (step != BackupStep.COPYING && step != BackupStep.CHECKING) Note("It carries on if you switch to another app.", Modifier.padding(top = 8.dp))
    }
}

internal val BackupResult.done
    get() = when (this) {
        BackupResult.SAVED -> "Backup saved"
        BackupResult.RESTORED -> "Welcome back. Everything is restored."
        else -> null
    }

internal val BackupResult.problem
    get() = when (this) {
        BackupResult.SAVE_FAILED -> "The backup could not be saved. Check your free space and try again."
        BackupResult.RESTORE_FAILED -> "The backup could not be restored. Nothing was changed."
        BackupResult.STILL_RECORDING -> "Finish your activity first, then restore."
        BackupResult.SAVED, BackupResult.RESTORED -> null
    }
