package app.meel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.meel.core.sensors.RecordingService
import app.meel.core.sensors.StepTracker
import app.meel.feature.account.AccountPage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject
import app.meel.core.design.R as DesignR

private const val RELOCK_MILLIS = 60_000L
private val HEALTH_PRIVACY = setOf("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE", "android.intent.action.VIEW_PERMISSION_USAGE")

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var steps: StepTracker
    private val root: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openRequested(intent)
        addShortcuts()
        // Restarts on every resume, so it also begins right after the permission dialog closes.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { steps.track(this@MainActivity) } }
        setContent { Root(root) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequested(intent)
    }

    override fun onStart() {
        super.onStart()
        val isLongAway = root.stoppedAt > 0 && SystemClock.elapsedRealtime() - root.stoppedAt > RELOCK_MILLIS
        if (isLongAway && RecordingService.state.value == null) root.lock()
    }

    override fun onStop() {
        super.onStop()
        root.stoppedAt = SystemClock.elapsedRealtime()
        StepsWidget.refresh(this)
    }

    private fun openRequested(intent: Intent) {
        if (intent.action in HEALTH_PRIVACY) root.open(AccountPageKey(AccountPage.ABOUT))
        when (intent.getStringExtra(RecordingService.EXTRA_OPEN)) {
            OPEN_RUN -> root.open(ReadyKey(isWalk = false))
            OPEN_WALK -> root.open(ReadyKey(isWalk = true))
            OPEN_STEPS -> root.open(StepsKey)
            RecordingService.OPEN_LIVE -> root.open(LiveKey)
        }
    }

    private fun addShortcuts() {
        val shortcuts = listOf(
            Triple(OPEN_RUN, R.string.start_run, DesignR.drawable.ic_person_simple_run),
            Triple(OPEN_WALK, R.string.start_walk, DesignR.drawable.ic_person_simple_walk),
        ).map { (target, label, icon) ->
            ShortcutInfoCompat.Builder(this, target).setShortLabel(getString(label))
                .setIcon(IconCompat.createWithResource(this, icon)).setIntent(intent(this, target)).build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(this, shortcuts)
    }

    companion object {
        const val OPEN_RUN = "run"
        const val OPEN_STEPS = "steps"
        private const val OPEN_WALK = "walk"

        fun intent(context: Context, target: String): Intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW).putExtra(RecordingService.EXTRA_OPEN, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
