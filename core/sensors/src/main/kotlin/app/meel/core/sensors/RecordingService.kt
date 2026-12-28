package app.meel.core.sensors

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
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
import app.meel.core.tracking.RunClock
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes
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

    /** Kept apart so that a service that said nothing does not start a speech engine just to close it. */
    private val speech = lazy { Voice(this) }
    private val voice by speech
    private val coach by lazy { RunCoach(this, voice) }
    private val notification by lazy { RecordingNotification(this, ::command) }
    /** One run's own state, so that nothing carries over to the next run of the same service instance. */
    private class Run {
        var job: Job? = null
        val whenRestored = CompletableDeferred<Unit>()
        /** Completed once the countdown before a start is over. */
        val countedDown = CompletableDeferred<Unit>()
        /** When the countdown ends, in time since boot. Zero for a run that had none. */
        var beginsAtElapsed = 0L
        val pending = mutableListOf<Fix>()
        val pendingHeart = mutableListOf<HeartSample>()
        var session: JournalSession? = null
        /** Set before [session]. */
        lateinit var clock: RunClock
        var engine: RunEngine? = null
        var stepsBefore = 0L
        var stepsFrom: Long? = null
        var intervals: IntervalClock? = null
        var guide: RouteGuide? = null
        /** Time since boot of the pause that is on, null while recording. */
        var pausedAtElapsed: Long? = null
        /** Time since boot from which positions are due every second again. */
        var resumedAtNanos = 0L
        val positionInterval = MutableStateFlow(recordingInterval(null))
    }

    /** The latest run, null before the first. */
    private var run: Run? = null
    private var ending: Job? = null
    /** The [run] that [ending] belongs to, null for one from before a kill. */
    private var ended: Run? = null
    /** Android ignores a stop with this id when a newer command is already on its way. */
    private var lastStartId = 0
    private var profile: Profile? = null
    private var stepCounter: Long? = null

    /** Keeps cues and the journal going when the screen is off and the phone would otherwise sleep. */
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meel:recording")
            .apply { setReferenceCounted(false) }
    }

    /** When the recording was last running, also with no GPS. */
    private val alive by lazy { getSharedPreferences("recording", MODE_PRIVATE) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        val command = ServiceCommand.of(intent?.action)
        val phase = when {
            ending?.isActive == true && ended === run -> RunPhase.ENDING
            run?.job?.isActive == true -> RunPhase.RECORDING
            else -> RunPhase.NONE
        }
        when (stepFor(command, phase)) {
            ServiceStep.IGNORE -> {
                if (phase != RunPhase.NONE) return START_STICKY
                // Nothing was counting down, so this intent must not leave a service behind.
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ServiceStep.END -> {
                // Saving or deleting what was recorded needs no location, so it works without the permission.
                if (phase == RunPhase.NONE) enterForeground()
                finish(isKept = command == ServiceCommand.FINISH)
                return START_STICKY
            }
            ServiceStep.BEGIN -> {
                // Approximate location is enough for Android to allow the service, but not to measure a route.
                if (!(enterForeground() && canLocate())) {
                    if (command == ServiceCommand.START) notification.tellNotStarted() else notification.askToResume(canLocate())
                    // A save that is still going keeps the service, and stops it when done.
                    if (ending?.isActive == true) return START_STICKY
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf(lastStartId)
                    return START_NOT_STICKY
                }
                val next = Run()
                if (command == ServiceCommand.START) next.beginsAtElapsed = intent?.getLongExtra(EXTRA_AT, 0) ?: 0
                run = next
                next.job = lifecycleScope.launch {
                    ending?.join()
                    record(next, intent)
                }
            }
            ServiceStep.FORWARD -> Unit
        }
        val current = run ?: return START_STICKY
        when (command) {
            ServiceCommand.GO -> current.countedDown.complete(Unit)
            ServiceCommand.CANCEL -> callOff(current, intent?.getLongExtra(EXTRA_AT, 0) ?: 0)
            ServiceCommand.PAUSE -> lifecycleScope.launch { current.whenRestored.await(); setRunning(current, false) }
            ServiceCommand.RESUME -> lifecycleScope.launch { current.whenRestored.await(); setRunning(current, true) }
            ServiceCommand.LAP -> {
                val at = intent?.getLongExtra(EXTRA_AT, SystemClock.elapsedRealtime()) ?: SystemClock.elapsedRealtime()
                lifecycleScope.launch { current.whenRestored.await(); addLap(current, at, isSpoken = true) }
            }
            else -> Unit
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (speech.isInitialized()) voice.close()
        super.onDestroy()
    }

    /**
     * Takes back a start that was called off during its countdown. It goes by the time of that tap, because on a busy
     * phone it can arrive after the run has begun. Only what this start wrote is deleted.
     */
    private fun callOff(starting: Run, tappedElapsed: Long) {
        if (tappedElapsed >= starting.beginsAtElapsed) return
        starting.job?.cancel()
        lifecycleScope.launch {
            starting.job?.join()
            starting.session?.let { journal.discard(it.id) }
            // A new start may have come meanwhile.
            if (run !== starting) return@launch
            releaseWakeLock()
            // A save that is still going stops the service itself, if its run counts as the latest again.
            if (ending?.isActive == true) run = ended else leave()
        }
    }

    /** The service is up from the tap on Start, because Android may refuse to start it once the phone is locked. */
    private suspend fun countDown(run: Run) {
        val left = run.beginsAtElapsed - SystemClock.elapsedRealtime()
        if (left > 0) {
            // A phone locked at once may sleep, which would hold the countdown up.
            wakeLock.acquire(left + 1.minutes.inWholeMilliseconds)
            withTimeoutOrNull(left) { run.countedDown.await() }
        }
        run.countedDown.complete(Unit)
    }

    private suspend fun record(run: Run, intent: Intent?) = coroutineScope {
        val isNew = intent?.action == ServiceCommand.START.action
        if (isNew) countDown(run)
        val me = account.current()
        var unfinished = journal.unfinished()
        if (unfinished == null && !isNew || me == null) {
            leave()
            return@coroutineScope
        }
        // Start means a new activity. An interrupted one from before is saved, never carried on.
        while (isNew && unfinished != null) {
            save(unfinished, clock = null)
            unfinished = journal.unfinished()
        }
        profile = me
        var clock = unfinished?.let { clockFor(it) }
        val current = unfinished ?: run {
            val plan = intent?.getStringExtra(EXTRA_PLAN)?.let(Plan::fromJson) ?: Plan()
            val new = RunClock.resume(null, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            clock = new
            JournalSession(
                id = new.now(),
                type = if (intent?.getBooleanExtra(EXTRA_WALK, false) == true) ActivityType.WALK else ActivityType.RUN,
                plan = plan,
                hasAutoPause = usesAutoPause(me, plan),
            ).also { journal.start(it) }
        }
        run.clock = checkNotNull(clock)
        keep(run.clock, current.id)
        run.session = current
        restore(run, current, me, isNew)
        if (isNew) {
            if (me.hasVoice) voice.say("Let's go")
            setRunning(run, true, at = current.id)
        }
        run.whenRestored.complete(Unit)
        launch { account.profile.collect { if (it != null) profile = it } }
        followSteps()
        followHeart(run)
        keepTime(run, current.id)
        // A new interval ends the running request and makes another.
        run.positionInterval.collectLatest { interval ->
            location.positions(interval).collect { position ->
                val fix = position.toFix(run.clock, stepCounter)
                if (state.value?.isPaused == false) {
                    run.engine?.add(fix)
                    run.pending += fix
                    // Walking to a shop during a pause is not leaving the route.
                    run.guide?.update(Position(fix.latitude, fix.longitude), fix.accuracyM)
                }
                publish(run, fix)
            }
        }
    }

    /** The clock of a run from before a kill. */
    private suspend fun clockFor(session: JournalSession): RunClock {
        val isSameBoot = alive.getInt(KEY_BOOT, -1) == bootCount() && alive.getLong(KEY_CLOCK_RUN, -1) == session.id
        val saved = if (isSameBoot) alive.getLong(KEY_CLOCK, 0) else null
        val lastKnown = if (saved != null) 0 else {
            val logged = listOfNotNull(journal.events(session.id).lastOrNull()?.atMillis, journal.fixes(session.id).lastOrNull()?.atMillis)
            maxOf(alive.getLong(KEY_ALIVE, 0), logged.maxOrNull() ?: session.id)
        }
        return RunClock.resume(saved, System.currentTimeMillis(), SystemClock.elapsedRealtime(), lastKnown)
    }

    private fun keep(clock: RunClock, sessionId: Long) =
        alive.edit().putLong(KEY_CLOCK, clock.offsetMillis).putLong(KEY_CLOCK_RUN, sessionId).putInt(KEY_BOOT, bootCount()).apply()

    private fun bootCount() = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)

    private fun RunClock.now() = at(SystemClock.elapsedRealtime())

    private fun aliveSteps() = alive.getLong(KEY_STEPS, -1).takeIf { it >= 0 }

    private suspend fun restore(run: Run, current: JournalSession, me: Profile, isNew: Boolean) {
        var events = if (isNew) emptyList() else journal.begunEvents(current.id)
        val fixes = journal.fixes(current.id)
        if (!isNew) {
            val gap = interruption(events, fixes, alive.getLong(KEY_ALIVE, 0), aliveSteps(), run.clock.now(), stepSensor.read())
            if (gap.isNotEmpty()) {
                // Cancelling between the two would leave the run paused.
                withContext(NonCancellable) { gap.forEach { journal.append(current.id, it) } }
                events = events + gap
            }
        }
        val restored = RunEngine.replay(current.type, current.hasAutoPause, events, fixes)
        run.engine = restored
        val now = restored.snapshot(run.clock.now())
        run.intervals = current.plan.intervals?.let(::IntervalClock)?.apply { now.points.forEach { advance(it.movingMillis, it.distanceM) } }
        coach.begin(now, me.units, current.plan)
        val way = current.plan.routeId?.let { routes.way(it) }.orEmpty()
        run.guide = way.takeIf { it.isNotEmpty() }?.let(::RouteGuide)
        events.zipWithNext { from, to ->
            if (from.isRunning && from.stepCounter != null && to.stepCounter != null) run.stepsBefore += to.stepCounter!! - from.stepCounter!!
        }
        run.stepsFrom = events.lastOrNull()?.takeIf { it.isRunning }?.stepCounter
        run.pausedAtElapsed = SystemClock.elapsedRealtime().takeIf { events.lastOrNull()?.isRunning == false }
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
    private fun CoroutineScope.followHeart(run: Run) {
        launch {
            account.profile.map { it?.heartSensor }.distinctUntilChanged().collectLatest { address ->
                mutableState.value = state.value?.copy(heart = null)
                if (address == null) return@collectLatest
                heartSensor.readings(address).collect { bpm ->
                    val live = state.value ?: return@collect
                    mutableState.value = live.copy(heart = bpm)
                    if (bpm != null && !live.isPaused) run.pendingHeart += HeartSample(run.clock.now(), bpm)
                }
            }
        }
    }

    /** Standing still is part of a rest between intervals, so the clock must not stop there. */
    private fun usesAutoPause(me: Profile, plan: Plan) = me.hasAutoPause && plan.intervals == null

    private fun CoroutineScope.keepTime(run: Run, sessionId: Long) {
        launch {
            var tick = 0
            try {
                while (true) {
                    publish(run)
                    if (tick % 2 == 0) notification.show(state.value)
                    if (tick % 5 == 0) holdWakeLock()
                    if (tick % 5 == 4) {
                        flush(run, sessionId)
                        alive.edit().putLong(KEY_ALIVE, run.clock.now()).putLong(KEY_STEPS, stepCounter ?: -1).apply()
                    }
                    tick++
                    delay(1.seconds)
                }
            } finally {
                releaseWakeLock()
            }
        }
    }

    /** A pause records nothing, so the phone may sleep through a forgotten one. The timeout is renewed while running. */
    private fun holdWakeLock() {
        if (state.value?.isPaused == false) wakeLock.acquire(10.minutes.inWholeMilliseconds) else releaseWakeLock()
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun publish(run: Run, fix: Fix? = null) {
        val now = run.engine?.snapshot(run.clock.now()) ?: return
        val live = state.value ?: return
        val counter = stepCounter
        val from = run.stepsFrom
        val current = if (counter != null && from != null && !live.isPaused) (counter - from).coerceAtLeast(0) else 0
        val here = fix ?: live.here
        run.positionInterval.value = recordingInterval(run.pausedAtElapsed?.let { SystemClock.elapsedRealtime() - it })
        mutableState.value = live.copy(
            snapshot = now, snapshotAt = SystemClock.elapsedRealtime(), here = here, accuracyM = here?.accuracyM,
            // Right after a long pause the last position is old only because few were asked for.
            isGpsLost = here != null && gpsExpiresIn(maxOf(here.elapsedNanos, run.resumedAtNanos), SystemClock.elapsedRealtime()) <= 0,
            steps = if (counter == null) null else run.stepsBefore + current,
            stage = run.intervals?.advance(now.movingMillis, now.distanceM), routeState = run.guide?.state,
        )
        val me = profile ?: return
        val isNewSplit = coach.follow(state.value ?: return, me.hasVoice)
        if (isNewSplit && me.hasAutoLap) lifecycleScope.launch { addLap(run, SystemClock.elapsedRealtime(), isSpoken = false) }
    }

    /** [tappedElapsed] is the time since boot of the tap. */
    private suspend fun addLap(run: Run, tappedElapsed: Long, isSpoken: Boolean) {
        // A tap for a run that has been replaced since.
        if (run !== this.run) return
        val current = run.session ?: return
        val live = state.value ?: return
        val now = run.engine?.snapshot(run.clock.at(tappedElapsed)) ?: return
        if (live.isPaused || live.isSaving) return
        val last = live.laps.lastOrNull()
        val lap = Lap((last?.number ?: 0) + 1, now.movingMillis, now.movingMillis - (last?.totalMillis ?: 0), now.distanceM)
        mutableState.value = live.copy(laps = live.laps + lap)
        journal.append(current.id, lap)
        if (!isSpoken) return
        coach.buzz()
        if (profile?.hasVoice == true) voice.say("Lap ${lap.number}, ${Format.spokenDuration(lap.lapMillis)}")
    }

    private suspend fun setRunning(run: Run, isRunning: Boolean, at: Long = run.clock.now()) {
        if (run !== this.run) return
        val current = run.session ?: return
        val live = state.value ?: return
        // A button tapped just before the save began must not add to the log.
        if (live.isSaving || live.isPaused == !isRunning && at != current.id) return
        val event = RunEvent(at, isRunning, stepCounter ?: stepSensor.read())
        run.engine?.apply(event)
        val from = run.stepsFrom
        val counter = event.stepCounter
        if (!isRunning && from != null && counter != null) run.stepsBefore += (counter - from).coerceAtLeast(0)
        run.stepsFrom = counter.takeIf { isRunning }
        run.pausedAtElapsed = SystemClock.elapsedRealtime().takeUnless { isRunning }
        if (isRunning) run.resumedAtNanos = SystemClock.elapsedRealtimeNanos()
        // Before the write suspends, so no tick in between takes this for an automatic resume.
        mutableState.value = state.value?.copy(isPaused = !isRunning)
        // Before the write too, which a phone going back to sleep could hold up.
        holdWakeLock()
        journal.append(current.id, event)
        publish(run)
        notification.show(state.value)
        // The start has its own greeting.
        if (at != current.id && profile?.hasVoice == true) voice.say(if (isRunning) "Resumed" else "Paused")
    }

    private suspend fun flush(run: Run, sessionId: Long) {
        val fixes = run.pending.toList()
        if (fixes.isNotEmpty()) journal.append(sessionId, fixes)
        run.pending.subList(0, fixes.size).clear()
        val beats = run.pendingHeart.toList()
        if (beats.isNotEmpty()) journal.appendHeart(sessionId, beats)
        run.pendingHeart.subList(0, beats.size).clear()
    }

    private fun finish(isKept: Boolean) {
        val wasLive = state.value != null
        mutableState.value = state.value?.copy(isSaving = true)
        if (wasLive) notification.show(state.value) // takes the buttons away at once
        // A run that is over keeps nothing to save here; the journal says what is left.
        val own = run?.takeIf { it.job?.isActive == true }
        run = own
        ended = own
        val before = ending
        ending = lifecycleScope.launch {
            withContext(NonCancellable) {
                own?.job?.cancelAndJoin()
                before?.join()
                val current = own?.session ?: journal.unfinished()
                if (current != null && isKept) {
                    own?.let { flush(it, current.id) }
                    val id = save(current, own?.clock?.takeIf { wasLive })
                    if (run === own) mutableFinished.value = id
                } else if (current != null) {
                    journal.discard(current.id)
                }
                // A new recording may have been started while this one was being saved.
                if (run === own) leave()
            }
        }
    }

    /** A recording found again after a crash or reboot has no [clock] running and ended when it was last known to run. */
    private suspend fun save(current: JournalSession, clock: RunClock?): Long {
        val events = journal.begunEvents(current.id)
        if (events.last().isRunning) {
            val end = if (clock != null) {
                RunEvent(clock.now(), false, stepCounter ?: stepSensor.read())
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

    /**
     * A plain start, which tapping a notification allows. After a foreground start Android closes the app when the
     * service cannot go to the foreground, as when the location permission was taken back since the notification.
     */
    private fun command(command: ServiceCommand): PendingIntent = PendingIntent.getService(
        this, 0, Intent(this, RecordingService::class.java).setAction(command.action), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun canLocate() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "RecordingService"
        /** Names the screen MainActivity should show. */
        const val EXTRA_OPEN = "open"
        const val OPEN_LIVE = "live"
        private const val EXTRA_WALK = "walk"
        private const val EXTRA_PLAN = "plan"
        private const val EXTRA_AT = "at"
        private const val KEY_ALIVE = "alive"
        private const val KEY_CLOCK = "clock"
        private const val KEY_CLOCK_RUN = "clockRun"
        private const val KEY_BOOT = "boot"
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

        /**
         * Call from a visible screen: Android allows location services to start only from there. The activity begins
         * at [beginsAtElapsed], in time since boot.
         */
        fun start(context: Context, type: ActivityType, plan: Plan, beginsAtElapsed: Long) = send(context, ServiceCommand.START) {
            putExtra(EXTRA_AT, beginsAtElapsed)
            putExtra(EXTRA_WALK, type == ActivityType.WALK)
            putExtra(EXTRA_PLAN, plan.toJson())
        }

        /** Begins now instead of at the end of the countdown. */
        fun startNow(context: Context) = send(context, ServiceCommand.GO)

        fun cancelStart(context: Context) = SystemClock.elapsedRealtime().let { at -> send(context, ServiceCommand.CANCEL) { putExtra(EXTRA_AT, at) } }

        fun pause(context: Context) = send(context, ServiceCommand.PAUSE)

        fun resume(context: Context) = send(context, ServiceCommand.RESUME)

        /** Takes the time of the tap, not of its arrival here. */
        fun lap(context: Context) = SystemClock.elapsedRealtime().let { at -> send(context, ServiceCommand.LAP) { putExtra(EXTRA_AT, at) } }

        fun finish(context: Context) = send(context, ServiceCommand.FINISH)

        fun discard(context: Context) = send(context, ServiceCommand.DISCARD)

        /**
         * Only called from a visible screen, where a plain start is allowed. After startForegroundService Android
         * closes the app when the service cannot go to the foreground, for example without the location permission.
         */
        private fun send(context: Context, command: ServiceCommand, extras: Intent.() -> Unit = {}) {
            context.startService(Intent(context, RecordingService::class.java).setAction(command.action).apply(extras))
        }
    }
}
