package app.meel

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.meel.core.data.DatabaseRecovery
import app.meel.core.design.MeelTheme
import app.meel.core.model.ThemeMode
import app.meel.core.sensors.RecordingService
import app.meel.core.sensors.StepTracker
import app.meel.feature.account.RecoveryScreen
import app.meel.feature.activities.clearOldExports
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject
import app.meel.core.design.R as DesignR

private const val RELOCK_MILLIS = 60_000L

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // Lazy, like the view model, so nothing opens the database before it is known that it can be.
    @Inject lateinit var steps: Lazy<StepTracker>
    @Inject lateinit var recovery: DatabaseRecovery
    private val root: RootViewModel by viewModels()
    /** False while the recovery screen is shown instead of the app. */
    private var isOpen = false
    private val lockScreen = registerForActivityResult(StartActivityForResult()) { if (it.resultCode == RESULT_OK) root.unlocked() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        addShortcuts()
        val isNew = savedInstanceState == null
        if (!recovery.isNeeded) return open(isNew, startsWithRestore = false)
        setContent {
            MeelTheme(ThemeMode.SYSTEM) {
                RecoveryScreen { restoresBackup ->
                    recovery.startOver()
                    open(isNew, restoresBackup)
                }
            }
        }
    }

    private fun open(isNew: Boolean, startsWithRestore: Boolean) {
        isOpen = true
        // A task reopened from the recent apps brings its first intent along, which was answered long ago.
        if (isNew && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openRequested(intent)
        // Restarts on every resume, so it also begins right after the permission dialog closes.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { steps.get().track(this@MainActivity) } }
        // Asked again on each resume: opening Meel from its icon or widget clears whatever lay on top.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                root.state.collect { if (root.needsLockScreen()) lockScreen.launch(Intent(this@MainActivity, LockActivity::class.java)) }
            }
        }
        setContent { Root(root, startsWithRestore) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isOpen) openRequested(intent)
    }

    override fun onStart() {
        super.onStart()
        clearOldExports(this)
        if (!isOpen) return
        val isLongAway = root.stoppedAt > 0 && SystemClock.elapsedRealtime() - root.stoppedAt > RELOCK_MILLIS
        // Also during a recording: the lock screen then offers the live screen and nothing else.
        if (isLongAway) root.lock()
    }

    override fun onStop() {
        super.onStop()
        if (!isOpen) return
        root.stoppedAt = SystemClock.elapsedRealtime()
        StepsWidget.refresh(this)
    }

    private fun openRequested(intent: Intent) {
        val files = intent.handedOverFiles()
        if (files.isNotEmpty()) root.incoming.value = files
        when (intent.getStringExtra(RecordingService.EXTRA_OPEN)) {
            OPEN_RUN -> root.open(ReadyKey(isWalk = false))
            OPEN_WALK -> root.open(ReadyKey(isWalk = true))
            OPEN_STEPS -> root.open(StepsKey)
            RecordingService.OPEN_LIVE -> root.open(LiveKey)
        }
    }

    /** Files another app asks to open or shares. Only content addresses, so none can point at Meel's own files. */
    private fun Intent.handedOverFiles(): List<Uri> = when (action) {
        Intent.ACTION_VIEW -> listOfNotNull(data)
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }.filter { it.scheme == ContentResolver.SCHEME_CONTENT }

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
