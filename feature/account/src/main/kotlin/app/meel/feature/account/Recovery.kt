package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose

/** Shown instead of the app when the database cannot be opened any more. [onStartOver] deletes it. */
@Composable
fun RecoveryScreen(onStartOver: (restoresBackup: Boolean) -> Unit) {
    // Which button was pressed, null while nothing is being asked.
    var restores by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Page(stringResource(R.string.account_cannot_open), bottom = {
        MeelButton(stringResource(R.string.account_restore_title), { restores = true })
        MeelButton(stringResource(R.string.account_start_over), { restores = false }, kind = ButtonKind.SECONDARY)
    }) {
        Panda(PandaPose.WAVE, Modifier.width(150.dp).align(Alignment.CenterHorizontally))
        Note(
            stringResource(R.string.account_key_lost),
            Modifier.padding(top = 20.dp),
        )
        Note(stringResource(R.string.account_backup_brings_back), Modifier.padding(top = 12.dp))
    }
    restores?.let {
        ConfirmDialog(
            stringResource(R.string.account_delete_unreadable), stringResource(R.string.account_delete_unreadable_text),
            stringResource(R.string.account_delete), { onStartOver(it) }, { restores = null },
        )
    }
}
