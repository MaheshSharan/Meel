package app.meel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelTheme
import app.meel.core.map.LocalMapChoice
import app.meel.core.model.ThemeMode
import app.meel.core.sensors.RecordingService
import app.meel.feature.account.AccountViewModel
import app.meel.feature.account.LoginFlow
import app.meel.feature.record.LiveScreen
import dagger.hilt.android.AndroidEntryPoint

/**
 * The app lock over a running app. Being its own window, it hides what is underneath, dialogs included, from
 * touch and screen readers, while [MainActivity] keeps its place and still receives what a file picker returns.
 *
 * While something is being recorded it shows the live screen, so a run can be followed and stopped without
 * unlocking. Minimizing that leads to the login, not into the app.
 */
@AndroidEntryPoint
class LockActivity : ComponentActivity() {
    private val account: AccountViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        keepPrivate(isLocked = true)
        // Back leaves the app: there is no way past the lock in that direction.
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        setContent {
            val profile by account.profile.collectAsStateWithLifecycle()
            val live by RecordingService.state.collectAsStateWithLifecycle()
            var asksLogin by rememberSaveable { mutableStateOf(false) }
            val map = rememberMapChoice(
                profile,
                { look -> account.update { it.copy(mapLook = look) } },
                { key -> account.update { it.copy(esriKey = key) } },
            )
            MeelTheme(profile?.theme ?: ThemeMode.SYSTEM) {
                SystemBars()
                CompositionLocalProvider(LocalMapChoice provides map) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (live != null && !asksLogin) {
                            // Once it is discarded or finished, [live] is null and the login shows.
                            LiveScreen(onMinimize = { asksLogin = true }, onClosed = {})
                        } else {
                            BackHandler(live != null) { asksLogin = false }
                            LoginFlow(
                                onUnlocked = {
                                    setResult(RESULT_OK)
                                    finish()
                                },
                                model = account,
                            )
                        }
                    }
                }
            }
        }
    }
}
