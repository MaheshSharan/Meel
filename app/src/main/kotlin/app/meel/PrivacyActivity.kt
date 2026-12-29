package app.meel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.meel.core.design.MeelTheme
import app.meel.core.model.ThemeMode
import app.meel.feature.account.PrivacyPage
import dagger.hilt.android.AndroidEntryPoint

/** What Health Connect opens. It works signed out and locked, and shows nothing personal. */
@AndroidEntryPoint
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { MeelTheme(ThemeMode.SYSTEM) { PrivacyPage(::finish) } }
    }
}
