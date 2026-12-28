package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Page("Your data cannot be opened", bottom = {
        MeelButton("Restore a backup", { restores = true })
        MeelButton("Start over", { restores = false }, kind = ButtonKind.SECONDARY)
    }) {
        Panda(PandaPose.WAVE, Modifier.width(150.dp).align(Alignment.CenterHorizontally))
        Note(
            "This phone lost the key that unlocks Meel's data, so what is stored here can no longer be read. " +
                "Restart the phone and open Meel once more before you give up on it.",
            Modifier.padding(top = 20.dp),
        )
        Note("A backup file you saved earlier brings your activities back.", Modifier.padding(top = 12.dp))
    }
    restores?.let {
        ConfirmDialog(
            "Delete the unreadable data?", "Everything Meel has stored on this phone is removed for good. Backup files are not touched.",
            "Delete", { onStartOver(it) }, { restores = null },
        )
    }
}
