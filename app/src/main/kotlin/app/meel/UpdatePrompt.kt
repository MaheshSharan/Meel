package app.meel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Note
import app.meel.core.design.ProgressTrack
import app.meel.core.sensors.RecordingService
import app.meel.core.update.AppUpdater
import app.meel.core.update.InstallStep
import app.meel.core.update.NoteBlock
import app.meel.core.update.noteBlocks
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

@HiltViewModel
internal class UpdatePromptViewModel @Inject constructor(updater: Optional<AppUpdater>) : ViewModel() {
    val updater = updater.getOrNull()
}

/** Offers a new release with its notes. It waits while an activity is recorded, as installing closes Meel. */
@Composable
internal fun UpdatePrompt(model: UpdatePromptViewModel = hiltViewModel()) {
    val updater = model.updater ?: return
    val state by updater.state.collectAsStateWithLifecycle()
    val live by RecordingService.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        updater.checkOnOpen()
        // Installing closes Meel, so it never carries on by itself during a recording.
        if (RecordingService.state.value == null) updater.onReturn()
        onPauseOrDispose {}
    }
    val release = state.release ?: return
    if (!state.isOffering || live != null) return
    val step = state.step
    val isBusy = step is InstallStep.Downloading || step == InstallStep.Installing || step == InstallStep.Confirming
    AlertDialog(
        // A tap beside the dialog must not throw a download away.
        onDismissRequest = { if (!isBusy) updater.dismiss() },
        title = { Text(stringResource(R.string.update_ready, release.version.toString()), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Column(Modifier.weight(1f, fill = false).heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    noteBlocks(release.notes).forEach { NoteLine(it) }
                }
                StepStatus(step)
            }
        },
        confirmButton = {
            if (step == InstallStep.Confirming) {
                TextButton(onClick = updater::confirm) { Text(stringResource(R.string.update_continue)) }
            } else if (!isBusy) {
                TextButton(onClick = updater::install) { Text(stringResource(if (step is InstallStep.Failed) R.string.update_try_again else R.string.update_now)) }
            }
        },
        dismissButton = {
            // Always there, so a missing answer from Android cannot trap the dialog.
            TextButton(onClick = updater::dismiss) {
                Text(
                    stringResource(when (step) {
                        is InstallStep.Downloading, InstallStep.Installing, InstallStep.Confirming -> R.string.update_cancel
                        else -> R.string.update_later
                    }),
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun NoteLine(block: NoteBlock) {
    when (block.kind) {
        NoteBlock.Kind.HEADING -> Text(
            block.text, Modifier.semantics { heading() }.padding(top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall,
        )
        NoteBlock.Kind.BULLET -> Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
            Note("•")
            Note(block.text)
        }
        NoteBlock.Kind.TEXT -> Note(block.text, Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun StepStatus(step: InstallStep) {
    val text = when (step) {
        InstallStep.Offered -> stringResource(R.string.update_data_stays)
        is InstallStep.Downloading -> stringResource(R.string.update_downloading, (step.share * 100).toInt().toString())
        InstallStep.NeedsPermission -> stringResource(R.string.update_allow_installs)
        InstallStep.Installing -> stringResource(R.string.update_installing)
        InstallStep.Confirming -> stringResource(R.string.update_android_asks)
        is InstallStep.Failed -> step.reason
    }
    val color = if (step is InstallStep.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    if (step is InstallStep.Downloading) ProgressTrack(step.share, Modifier.padding(top = 12.dp))
    // Percentages are not read out one by one.
    val spoken = if (step is InstallStep.Downloading) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Text(text, spoken.padding(top = 12.dp), color, style = MaterialTheme.typography.titleSmall)
}
