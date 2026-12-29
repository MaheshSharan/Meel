package app.meel.core.data

import android.util.Log
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.HeartSample
import app.meel.core.model.Lap
import app.meel.core.model.Plan
import app.meel.core.model.RunEvent
import javax.inject.Inject
import javax.inject.Singleton

data class JournalSession(val id: Long, val type: ActivityType, val plan: Plan, val hasAutoPause: Boolean)

/** Crash-safe log of the run in progress. */
@Singleton
class RunJournal @Inject internal constructor(private val dao: JournalDao) {
    suspend fun start(session: JournalSession) = dao.start(
        LiveSessionEntity(session.id, session.type, session.plan.toJson(), hasAutoPause = session.hasAutoPause),
    )

    suspend fun unfinished(): JournalSession? = dao.unfinished()?.let { JournalSession(it.id, it.type, it.plan.toPlan(), it.hasAutoPause) }

    suspend fun append(sessionId: Long, event: RunEvent) = dao.append(LiveEventEntity(sessionId, event))

    suspend fun append(sessionId: Long, fixes: List<Fix>) = dao.append(fixes.map { LiveFixEntity(sessionId, it) })

    suspend fun events(sessionId: Long): List<RunEvent> = dao.events(sessionId).map { it.event }

    /** The events, never empty. A kill or finish right after the start can come before its event is written, so it is added here. */
    suspend fun begunEvents(sessionId: Long): List<RunEvent> =
        events(sessionId).ifEmpty { listOf(RunEvent(sessionId, true, null)).onEach { append(sessionId, it) } }

    suspend fun fixes(sessionId: Long): List<Fix> = dao.fixes(sessionId).map { it.fix }

    suspend fun appendHeart(sessionId: Long, samples: List<HeartSample>) = dao.appendHeart(samples.map { HeartSampleEntity(sessionId, it) })

    suspend fun append(sessionId: Long, lap: Lap) = dao.save(listOf(LapEntity(sessionId, lap)))

    suspend fun laps(sessionId: Long): List<Lap> = dao.laps(sessionId).map { it.lap }

    suspend fun discard(sessionId: Long) {
        dao.delete(sessionId)
        dao.deleteLaps(sessionId)
    }

    /** A plan that cannot be read must not stop the recording from being saved. */
    private fun String?.toPlan(): Plan = try {
        if (this == null) Plan() else Plan.fromJson(this)
    } catch (e: IllegalArgumentException) {
        Log.w("RunJournal", "Unreadable plan: ${e.javaClass.simpleName}")
        Plan()
    }
}
