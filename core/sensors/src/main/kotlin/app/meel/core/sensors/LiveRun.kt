package app.meel.core.sensors

import android.os.SystemClock
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.Lap
import app.meel.core.model.Plan
import app.meel.core.model.Position
import app.meel.core.model.Units
import app.meel.core.tracking.IntervalStage
import app.meel.core.tracking.RouteState
import app.meel.core.tracking.RunSnapshot

/** Everything the screen and the notification show about the activity in progress. */
data class LiveRun(
    val type: ActivityType,
    val plan: Plan,
    val units: Units,
    val isPaused: Boolean = false,
    val isSaving: Boolean = false,
    val accuracyM: Float? = null,
    /** The last position is too old to say how good the signal is. */
    val isGpsLost: Boolean = false,
    val here: Fix? = null,
    val snapshot: RunSnapshot = RunSnapshot(),
    /** Phone uptime when [snapshot] was taken, so the screen can run the clock on between updates. */
    val snapshotAt: Long = SystemClock.elapsedRealtime(),
    val laps: List<Lap> = emptyList(),
    /** Null when steps cannot be counted. */
    val steps: Long? = null,
    /** Beats per minute, null without a connected sensor. */
    val heart: Int? = null,
    /** Null without intervals. */
    val stage: IntervalStage? = null,
    /** The way to follow, empty when none was picked. */
    val route: List<Position> = emptyList(),
    val routeState: RouteState? = null,
) {
    val isTicking get() = !isPaused && !isSaving && !snapshot.isAutoPaused

    fun clockMillis() = snapshot.movingMillis + if (isTicking) SystemClock.elapsedRealtime() - snapshotAt else 0
}
