package dev.visalan.instastopper.stats

/** Writes stat records. Every call is suspending, so callers run it off the main thread. */
class StatsRecorder(private val dao: StatsDao) {
    private var openSessionId: Long? = null

    /** Call once on service start. Ends sessions a killed service left open at their last heartbeat. */
    suspend fun recoverAbandonedSessions() = dao.closeAbandonedSessions()

    /** Call every tick. Keeps the open session's last-seen time fresh. */
    suspend fun heartbeat(at: Long) {
        if (openSessionId == null) return
        dao.touchOpenSessions(at)
    }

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
