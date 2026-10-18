package dev.visalan.instastopper.persistence

import dev.visalan.instastopper.engine.GuardState
import dev.visalan.instastopper.engine.PersistedGuard
import dev.visalan.instastopper.engine.Protection
import org.junit.Assert.assertEquals
import org.junit.Test

class PersistedGuardTest {
    @Test fun roundTripsThroughMap() {
        val guard = PersistedGuard(123_456L)
        assertEquals(guard, PersistedGuard.fromMap(guard.toMap()))
    }

    @Test fun protectionRoundTrips() {
        listOf(Protection.Active, Protection.Paused(9_000L), Protection.Off).forEach {
            val guard = PersistedGuard(42L, it)
            assertEquals(guard, PersistedGuard.fromMap(guard.toMap()))
        }
    }

    @Test fun oldDataWithoutProtectionKeysIsActive() {
        val guard = PersistedGuard.fromMap(mapOf(PersistedGuard.KEY_PASS_UNTIL to 5_000L))
        assertEquals(PersistedGuard(5_000L, Protection.Active), guard)
    }

    @Test fun emptyMapMeansNoPass() {
        assertEquals(GuardState.Idle, PersistedGuard.fromMap(emptyMap()).initialState(now = 1_000L))
    }

    @Test fun unexpiredPassSurvivesRestart() {
        assertEquals(
            GuardState.Passed(5_000L, reelShowing = false),
            PersistedGuard(5_000L).initialState(now = 1_000L),
        )
    }

    @Test fun expiredPassDoesNotSurviveRestart() {
        assertEquals(GuardState.Idle, PersistedGuard(900L).initialState(now = 1_000L))
        assertEquals(GuardState.Idle, PersistedGuard(1_000L).initialState(now = 1_000L))
    }
}
