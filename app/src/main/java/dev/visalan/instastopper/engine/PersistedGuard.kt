package dev.visalan.instastopper.engine

/** The part of guard state that must outlive the service: the current pass and the protection mode. */
data class PersistedGuard(
    val passUntil: Long,
    val protection: Protection = Protection.Active,
) {
    fun toMap(): Map<String, Long> = mapOf(
        KEY_PASS_UNTIL to passUntil,
        KEY_PROTECTION to modeCode(protection),
        KEY_PAUSE_UNTIL to ((protection as? Protection.Paused)?.until ?: 0L),
    )

    /** A restart resumes an unexpired pass and never invents one. */
    fun initialState(now: Long): GuardState =
        if (passUntil > now) GuardState.Passed(passUntil, reelShowing = false) else GuardState.Idle

    companion object {
        const val KEY_PASS_UNTIL = "pass_until"
        const val KEY_PROTECTION = "protection_mode"
        const val KEY_PAUSE_UNTIL = "pause_until"

        private const val MODE_ACTIVE = 0L
        private const val MODE_PAUSED = 1L
        private const val MODE_OFF = 2L

        private fun modeCode(p: Protection): Long = when (p) {
            Protection.Active -> MODE_ACTIVE
            is Protection.Paused -> MODE_PAUSED
            Protection.Off -> MODE_OFF
        }

        fun protectionFromMap(map: Map<String, Long>): Protection = when (map[KEY_PROTECTION]) {
            MODE_PAUSED -> Protection.Paused(map[KEY_PAUSE_UNTIL] ?: 0L)
            MODE_OFF -> Protection.Off
            else -> Protection.Active
        }

        fun fromMap(map: Map<String, Long>): PersistedGuard =
            PersistedGuard(map[KEY_PASS_UNTIL] ?: 0L, protectionFromMap(map))
    }
}
