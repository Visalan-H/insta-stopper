package dev.visalan.instastopper.stats

/** Writes stat records. Every call is suspending, so callers run it off the main thread. */
class StatsRecorder(private val dao: StatsDao) {
    private var openSessionId: Long? = null

    /** Call once on service start. Voids a session a crash left open. */
    suspend fun recoverFromCrash() = dao.voidOpenSessions()

    suspend fun record(kind: StatKind, at: Long) {
        dao.insertEvent(StatEventEntity(kind = kind.name, at = at))
    }

    suspend fun startSession(at: Long) {
        if (openSessionId != null) return
        openSessionId = dao.insertSession(ReelSessionEntity(startAt = at, endAt = null))
    }

    suspend fun endSession(at: Long) {
        if (openSessionId == null) return
        dao.closeOpenSessions(at)
        openSessionId = null
    }
}
