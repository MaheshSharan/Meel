package app.meel.core.sensors

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.JournalSession
import app.meel.core.data.RouteRepository
import app.meel.core.data.RunJournal
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.Format
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Plan
import app.meel.core.model.Position
import app.meel.core.model.Profile
import app.meel.core.model.RunEvent
import app.meel.core.tracking.IntervalClock
import app.meel.core.tracking.RouteGuide
import app.meel.core.tracking.RunEngine
import app.meel.core.tracking.RunSnapshot
import app.meel.core.tracking.interruption
import app.meel.core.tracking.stopPoint
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import javax.inject.Inject

/** Records in the foreground. Android may kill it at any time, so the journal is the truth and is replayed on restart. */
@AndroidEntryPoint
class RecordingService : LifecycleService() {
    @Inject lateinit var journal: RunJournal
    @Inject lateinit var activities: ActivityRepository
    @Inject lateinit var account: Account
    @Inject lateinit var location: LocationSource
    @Inject lateinit var stepSensor: StepSensor
    @Inject lateinit var stepTracker: StepTracker

    @Inject lateinit var routes: RouteRepository
    @Inject lateinit var heartSensor: HeartRateSensor

    private val voice by lazy { Voice(this) }
    private val coach by lazy { RunCoach(this, voice) }
    private val notification by lazy { RecordingNotification(this, ::command) }
    private val pending = mutableListOf<Fix>()
    private val pendingHeart = mutableListOf<HeartSample>()
    private val whenRestored = CompletableDeferred<Unit>()
    private var recording: Job? = null
    private var ending: Job? = null
    /** The [recording] that [ending] belongs to, null for one from before a kill. */
    private var ended: Job? = null
    /** Android ignores a stop with this id when a newer command is already on its way. */
    private var lastStartId = 0
    private var session: JournalSession? = null
    private var engine: RunEngine? = null
    private var profile: Profile? = null
    private var stepCounter: Long? = null
    private var stepsBefore = 0L
    private var stepsFrom: Long? = null
    private var intervals: IntervalClock? = null
    private var guide: RouteGuide? = null

    /** When the recording was last running, also with no GPS. */
    private val alive by lazy { getSharedPreferences("recording", MODE_PRIVATE) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        val isEnding = intent?.action == ACTION_FINISH || intent?.action == ACTION_DISCARD
        // After a kill any command can arrive first, so each one makes sure the recording is up again.
        if (recording == null) {
            // Approximate location is enough for Android to allow the service, but not to measure a route.
            val isForeground = enterForeground() && canLocate()
            // Saving or deleting what was recorded needs no location, so it works without the permission.
            if (!isEnding) {
                if (!isForeground) {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    if (intent?.action == ACTION_START) notification.tellNotStarted() else notification.askToResume(canLocate())
                    stopSelf(lastStartId)
                    return START_NOT_STICKY
                }
                recording = lifecycleScope.launch {
                    ending?.join()
                    record(intent)
                }
            }
        }
        when (intent?.action) {
            ACTION_PAUSE -> lifecycleScope.launch { whenRestored.await(); setRunning(false) }
            ACTION_RESUME -> lifecycleScope.launch { whenRestored.await(); setRunning(true) }
            ACTION_LAP -> {
                val at = intent.getLongExtra(EXTRA_AT, System.currentTimeMillis())
                lifecycleScope.launch { whenRestored.await(); addLap(at, isSpoken = true) }
            }
            ACTION_FINISH -> finish(isKept = true)
            ACTION_DISCARD -> finish(isKept = false)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        voice.close()
        super.onDestroy()
    }

    private suspend fun record(intent: Intent?) = coroutineScope {
        val me = account.current()
        val isNew = intent?.action == ACTION_START
        var unfinished = journal.unfinished()
        if (unfinished == null && !isNew || me == null) {
            leave()
            return@coroutineScope
        }
        // Start means a new activity. An interrupted one from before is saved, never carried on.
        while (isNew && unfinished != null) {
            save(unfinished, isLive = false)
            unfinished = journal.unfinished()
        }
        profile = me
        val current = unfinished ?: run {
            val plan = intent?.getStringExtra(EXTRA_PLAN)?.let(Plan::fromJson) ?: Plan()
            JournalSession(
                id = System.currentTimeMillis(),
                type = if (intent?.getBooleanExtra(EXTRA_WALK, false) == true) ActivityType.WALK else ActivityType.RUN,
                plan = plan,
                hasAutoPause = usesAutoPause(me, plan),
            ).also { journal.start(it) }
        }
        session = current
        restore(current, me, isNew)
        if (isNew) {
            if (me.hasVoice) voice.say("Let's go")
            setRunning(true, at = current.id)
        }
        whenRestored.complete(Unit)
        launch { account.profile.collect { if (it != null) profile = it } }
        followSteps()
        followHeart()
        keepTime(current.id)
        location.positions.collect { position ->
            val fix = position.toFix(stepCounter)
            if (state.value?.isPaused == false) {
                engine?.add(fix)
                pending += fix
                // Walking to a shop during a pause is not leaving the route.
                guide?.update(Position(fix.latitude, fix.longitude), fix.accuracyM)
            }
            publish(fix)
        }
    }

    private fun aliveSteps() = alive.getLong(KEY_STEPS, -1).takeIf { it >= 0 }

    private suspend fun restore(current: JournalSession, me: Profile, isNew: Boolean) {
        var events = if (isNew) emptyList() else journal.begunEvents(current.id)
        val fixes = journal.fixes(current.id)
        if (!isNew) {
            val gap = interruption(events, fixes, alive.getLong(KEY_ALIVE, 0), aliveSteps(), System.currentTimeMillis(), stepSensor.read())
            if (gap.isNotEmpty()) {
                // Cancelling between the two would leave the run paused.
                withContext(NonCancellable) { gap.forEach { journal.append(current.id, it) } }
                events = events + gap
            }
        }
        val restored = RunEngine.replay(current.type, current.hasAutoPause, events, fixes)
        engine = restored
        val now = restored.snapshot(System.currentTimeMillis())
        intervals = current.plan.intervals?.let(::IntervalClock)?.apply { now.points.forEach { advance(it.movingMillis, it.distanceM) } }
        coach.begin(now, me.units, current.plan)
        val way = current.plan.routeId?.let { routes.way(it) }.orEmpty()
        guide = way.takeIf { it.isNotEmpty() }?.let(::RouteGuide)
        events.zipWithNext { from, to ->
            if (from.isRunning && from.stepCounter != null && to.stepCounter != null) stepsBefore += to.stepCounter!! - from.stepCounter!!
        }
        stepsFrom = events.lastOrNull()?.takeIf { it.isRunning }?.stepCounter
        mutableState.value = LiveRun(
            current.type, current.plan, me.units, isPaused = events.lastOrNull()?.isRunning == false, laps = journal.laps(current.id), route = way,
        )
    }

    private fun CoroutineScope.followSteps() {
        launch {
            var recordedAt = 0L
            stepSensor.counter.collect {
                stepCounter = it
                if (SystemClock.elapsedRealtime() - recordedAt > 5_000) {
                    recordedAt = SystemClock.elapsedRealtime()
                    stepTracker.record(it)
                }
            }
        }
    }

    /** Only when the person has picked a sensor. A lost or refused connection never disturbs the recording. */
    private fun CoroutineScope.followHeart() {
        launch {
            account.profile.map { it?.heartSensor }.distinctUntilChanged().collectLatest { address ->
                mutableState.value = state.value?.copy(heart = null)
                if (address == null) return@collectLatest
                heartSensor.readings(address).collect { bpm ->
                    val live = state.value ?: return@collect
                    mutableState.value = live.copy(heart = bpm)
                    if (bpm != null && !live.isPaused) pendingHeart += HeartSample(System.currentTimeMillis(), bpm)
                }
            }
        }
    }

    /** Standing still is part of a rest between intervals, so the clock must not stop there. */
    private fun usesAutoPause(me: Profile, plan: Plan) = me.hasAutoPause && plan.intervals == null

    private fun CoroutineScope.keepTime(sessionId: Long) {
        launch {
            var tick = 0
            while (true) {
                publish()
                if (tick % 2 == 0) notification.show(state.value)
                if (tick % 5 == 4) {
                    flush(sessionId)
                    alive.edit().putLong(KEY_ALIVE, System.currentTimeMillis()).putLong(KEY_STEPS, stepCounter ?: -1).apply()
                }
                tick++
                delay(1.seconds)
            }
        }
    }

    private fun publish(fix: Fix? = null) {
        val now = engine?.snapshot(System.currentTimeMillis()) ?: return
        val live = state.value ?: return
        val counter = stepCounter
        val from = stepsFrom
        val current = if (counter != null && from != null && !live.isPaused) (counter - from).coerceAtLeast(0) else 0
        mutableState.value = live.copy(
            snapshot = now, snapshotAt = SystemClock.elapsedRealtime(), here = fix ?: live.here, accuracyM = fix?.accuracyM ?: live.accuracyM,
            steps = if (counter == null) null else stepsBefore + current,
            stage = intervals?.advance(now.movingMillis, now.distanceM), routeState = guide?.state,
        )
        val me = profile ?: return
        val isNewSplit = coach.follow(state.value ?: return, me.hasVoice)
        if (isNewSplit && me.hasAutoLap) lifecycleScope.launch { addLap(System.currentTimeMillis(), isSpoken = false) }
    }

    private suspend fun addLap(atMillis: Long, isSpoken: Boolean) {
        val current = session ?: return
        val live = state.value ?: return
        val now = engine?.snapshot(atMillis) ?: return
        if (live.isPaused || live.isSaving) return
        val last = live.laps.lastOrNull()
        val lap = Lap((last?.number ?: 0) + 1, now.movingMillis, now.movingMillis - (last?.totalMillis ?: 0), now.distanceM)
        mutableState.value = live.copy(laps = live.laps + lap)
        journal.append(current.id, lap)
        if (!isSpoken) return
        coach.buzz()
        if (profile?.hasVoice == true) voice.say("Lap ${lap.number}, ${Format.spokenDuration(lap.lapMillis)}")
    }

    private suspend fun setRunning(isRunning: Boolean, at: Long = System.currentTimeMillis()) {
        val current = session ?: return
        val live = state.value ?: return
        // A button tapped just before the save began must not add to the log.
        if (live.isSaving || live.isPaused == !isRunning && at != current.id) return
        val event = RunEvent(at, isRunning, stepCounter ?: stepSensor.read())
        engine?.apply(event)
        val from = stepsFrom
        val counter = event.stepCounter
        if (!isRunning && from != null && counter != null) stepsBefore += (counter - from).coerceAtLeast(0)
        stepsFrom = counter.takeIf { isRunning }
        // Before the write suspends, so no tick in between takes this for an automatic resume.
        mutableState.value = state.value?.copy(isPaused = !isRunning)
        journal.append(current.id, event)
        publish()
        notification.show(state.value)
        // The start has its own greeting.
        if (at != current.id && profile?.hasVoice == true) voice.say(if (isRunning) "Resumed" else "Paused")
    }

    private suspend fun flush(sessionId: Long) {
        val fixes = pending.toList()
        if (fixes.isNotEmpty()) journal.append(sessionId, fixes)
        pending.subList(0, fixes.size).clear()
        val beats = pendingHeart.toList()
        if (beats.isNotEmpty()) journal.appendHeart(sessionId, beats)
        pendingHeart.subList(0, beats.size).clear()
    }

    private fun finish(isKept: Boolean) {
        if (ending?.isActive == true && recording === ended) return // a second tap
        val wasLive = state.value != null
        mutableState.value = state.value?.copy(isSaving = true)
        if (wasLive) notification.show(state.value) // takes the buttons away at once
        val own = recording
        ended = own
        ending = lifecycleScope.launch {
            withContext(NonCancellable) {
                own?.cancelAndJoin()
                val current = session ?: journal.unfinished()
                if (current != null && isKept) {
                    flush(current.id)
                    val id = save(current, wasLive)
                    if (recording === own) mutableFinished.value = id
                } else if (current != null) {
                    journal.discard(current.id)
                }
                // A new recording may have been started while an interrupted one was being saved.
                if (recording === own) leave()
            }
        }
    }

    /** A recording found again after a crash or reboot, so not [isLive], ended when it was last known to run. */
    private suspend fun save(current: JournalSession, isLive: Boolean): Long {
        val events = journal.begunEvents(current.id)
        if (events.last().isRunning) {
            val end = if (isLive) {
                RunEvent(System.currentTimeMillis(), false, stepCounter ?: stepSensor.read())
            } else {
                stopPoint(events, journal.fixes(current.id), alive.getLong(KEY_ALIVE, 0), aliveSteps())
            }
            end?.let { journal.append(current.id, it) }
        }
        return activities.saveRecording(current.id, current.type)
    }

    private fun leave() {
        mutableState.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        notification.cancel() // the prompt to resume is not tied to the service
        stopSelf(lastStartId)
    }

    /** False when Android refuses: on a restart from the background, or without the location permission. */
    private fun enterForeground(): Boolean = try {
        val canCountSteps = checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        val health = if (canCountSteps && Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, RecordingNotification.ID, notification.ongoing(state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or health)
        true
    } catch (e: RuntimeException) { // SecurityException or ForegroundServiceStartNotAllowedException
        Log.w(TAG, "Android refused the foreground service", e)
        false
    }

    private fun command(action: String): PendingIntent = PendingIntent.getForegroundService(
        this, 0, Intent(this, RecordingService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun canLocate() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "RecordingService"
        private const val ACTION_START = "app.meel.START"
        internal const val ACTION_PAUSE = "app.meel.PAUSE"
        internal const val ACTION_RESUME = "app.meel.RESUME"
        internal const val ACTION_LAP = "app.meel.LAP"
        internal const val ACTION_FINISH = "app.meel.FINISH"
        private const val ACTION_DISCARD = "app.meel.DISCARD"
        /** Names the screen MainActivity should show. */
        const val EXTRA_OPEN = "open"
        const val OPEN_LIVE = "live"
        private const val EXTRA_WALK = "walk"
        private const val EXTRA_PLAN = "plan"
        private const val EXTRA_AT = "at"
        private const val KEY_ALIVE = "alive"
        private const val KEY_STEPS = "steps"

        private val mutableState = MutableStateFlow<LiveRun?>(null)
        private val mutableFinished = MutableStateFlow<Long?>(null)

        /** The activity in progress, or null. */
        val state: StateFlow<LiveRun?> = mutableState.asStateFlow()

        /** Id of the activity that was just saved, until its summary has been opened. */
        val finished: StateFlow<Long?> = mutableFinished.asStateFlow()

        fun finishedSeen() {
            mutableFinished.value = null
        }

        /** Call from a visible screen: Android allows location services to start only from there. */
        fun start(context: Context, type: ActivityType, plan: Plan) = send(context, ACTION_START) {
            putExtra(EXTRA_WALK, type == ActivityType.WALK)
            putExtra(EXTRA_PLAN, plan.toJson())
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)

        fun resume(context: Context) = send(context, ACTION_RESUME)

        /** Takes the time of the tap, not of its arrival here. */
        fun lap(context: Context) = System.currentTimeMillis().let { at -> send(context, ACTION_LAP) { putExtra(EXTRA_AT, at) } }

        fun finish(context: Context) = send(context, ACTION_FINISH)

        fun discard(context: Context) = send(context, ACTION_DISCARD)

        /**
         * Only called from a visible screen, where a plain start is allowed. After startForegroundService Android
         * closes the app when the service cannot go to the foreground, for example without the location permission.
         */
        private fun send(context: Context, action: String, extras: Intent.() -> Unit = {}) {
            context.startService(Intent(context, RecordingService::class.java).setAction(action).apply(extras))
        }
    }
}
