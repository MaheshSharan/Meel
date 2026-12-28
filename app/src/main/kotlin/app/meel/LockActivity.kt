package app.meel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelTheme
import app.meel.core.model.ThemeMode
import app.meel.feature.account.AccountViewModel
import app.meel.feature.account.LoginFlow
import dagger.hilt.android.AndroidEntryPoint

/**
 * The app lock over a running app. Being its own window, it hides what is underneath, dialogs included, from
 * touch and screen readers, while [MainActivity] keeps its place and still receives what a file picker returns.
 */
@AndroidEntryPoint
class LockActivity : ComponentActivity() {
    private val account: AccountViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Back leaves the app: there is no way past the lock in that direction.
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        setContent {
            val profile by account.profile.collectAsStateWithLifecycle()
            MeelTheme(profile?.theme ?: ThemeMode.SYSTEM) {
                SystemBars()
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
