package app.meel.feature.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.data.BackupResult
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import java.time.LocalDate

@Composable
internal fun BackupPage(model: AccountViewModel, onBack: () -> Unit, onRestore: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val work by model.backupWork.collectAsStateWithLifecycle()
    // Kept with the page, so a result from while it was closed shows once when it is opened.
    var result by rememberSaveable { mutableStateOf<BackupResult?>(null) }
    LaunchedEffect(work) {
        if (work.isRunning) result = null
        work.result?.let {
            result = it
            model.backupResultSeen()
        }
    }
    val password = rememberTextFieldState()
    val repeated = rememberTextFieldState()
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
            MeelButton(
                "Save backup", { target.launch("meel-${LocalDate.now()}.meel") }, icon = R.drawable.ic_download_simple,
                isEnabled = password.text.length >= SHORTEST_PASSWORD && isSame, isBusy = isBusy || work.isRunning,
            )
        }
        MeelButton("Restore from a file", onRestore, Modifier.padding(top = 14.dp), ButtonKind.SECONDARY, R.drawable.ic_upload_simple, isEnabled = !isBusy && !work.isRunning)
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

