package dev.visalan.instastopper.engine

/** The part of guard state that must outlive the service: when the current pass ends. */
data class PersistedGuard(val passUntil: Long) {
    fun toMap(): Map<String, Long> = mapOf(KEY_PASS_UNTIL to passUntil)

    /** A restart resumes an unexpired pass and never invents one. */
    fun initialState(now: Long): GuardState =
        if (passUntil > now) GuardState.Passed(passUntil, reelShowing = false) else GuardState.Idle

    companion object {
        const val KEY_PASS_UNTIL = "pass_until"

        fun fromMap(map: Map<String, Long>): PersistedGuard =
            PersistedGuard(map[KEY_PASS_UNTIL] ?: 0L)
    }
}
