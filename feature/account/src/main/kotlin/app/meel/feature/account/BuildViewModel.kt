package app.meel.feature.account

import androidx.lifecycle.ViewModel
import app.meel.core.update.AppUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject

/** What this build of Meel can do, for screens that say so. Needs no account. */
@HiltViewModel
internal class BuildViewModel @Inject constructor(updater: Optional<AppUpdater>) : ViewModel() {
    val updatesItself = updater.isPresent
}
