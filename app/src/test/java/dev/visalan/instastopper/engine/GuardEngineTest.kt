package dev.visalan.instastopper.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class GuardEngineTest {
    private var now = 1_000L
    private val engine = GuardEngine { now }

    private fun run(start: GuardState, vararg events: GuardEvent): Pair<GuardState, List<GuardEffect>> {
        var state = start
        val effects = mutableListOf<GuardEffect>()
        for (e in events) {
            val t = engine.handle(state, e)
            state = t.state
            effects += t.effects
        }
        return state to effects
    }

    @Test fun reelShownBlocksAndTakesAudioFocus() {
        val (state, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown)
        assertEquals(GuardState.Blocked, state)
        assertEquals(listOf(GuardEffect.ShowOverlay, GuardEffect.RequestAudioFocus), effects)
    }

    @Test fun repeatedReelShownWhileBlockedDoesNothing() {
        val (state, effects) = run(GuardState.Blocked, GuardEvent.ReelScreenShown)
        assertEquals(GuardState.Blocked, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun leaveHidesOverlayReleasesFocusAndPressesBack() {
        val (state, effects) = run(GuardState.Blocked, GuardEvent.LeaveTapped)
        assertEquals(GuardState.Leaving(1, now), state)
        assertEquals(
            listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus, GuardEffect.PressBack),
            effects,
        )
    }

    @Test fun reelGoneAfterBackFinishesQuietly() {
        val (state, effects) = run(GuardState.Leaving(1, now), GuardEvent.ReelScreenGone)
        assertEquals(GuardState.Idle, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun backRetriesWhileReelStillShowing() {
        val leaving = GuardState.Leaving(1, now)
        now += 500
        val (state, effects) = run(leaving, GuardEvent.ReelScreenShown)
        assertEquals(GuardState.Leaving(2, now), state)
        assertEquals(listOf(GuardEffect.PressBack), effects)
    }

    @Test fun reelShownTooSoonAfterBackIsIgnored() {
        val leaving = GuardState.Leaving(1, now)
        now += 100
        val (state, effects) = run(leaving, GuardEvent.ReelScreenShown)
        assertEquals(leaving, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun goesHomeAfterThreeBackPresses() {
        var state: GuardState = GuardState.Blocked
        val effects = mutableListOf<GuardEffect>()
        fun step(e: GuardEvent) {
            val t = engine.handle(state, e)
            state = t.state
            effects += t.effects
        }
        step(GuardEvent.LeaveTapped)
        repeat(3) {
            now += 500
            step(GuardEvent.ReelScreenShown)
        }
        assertEquals(GuardState.Idle, state)
        assertEquals(3, effects.count { it == GuardEffect.PressBack })
        assertEquals(GuardEffect.PressHome, effects.last())
    }

    @Test fun reelGoneWhileBlockedHidesOverlayAndReleasesFocus() {
        val (state, effects) = run(GuardState.Blocked, GuardEvent.ReelScreenGone)
        assertEquals(GuardState.Idle, state)
        assertEquals(listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus), effects)
    }

    @Test fun leavingInstagramOrScreenOffClearsBlock() {
        for (event in listOf(GuardEvent.InstagramLeftForeground, GuardEvent.ScreenOff)) {
            val (state, effects) = run(GuardState.Blocked, event)
            assertEquals(GuardState.Idle, state)
            assertEquals(listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus), effects)
        }
    }

    @Test fun idleIgnoresEverythingButReelShown() {
        val (state, effects) = run(
            GuardState.Idle,
            GuardEvent.ReelScreenGone,
            GuardEvent.LeaveTapped,
            GuardEvent.ScreenOff,
            GuardEvent.Tick(5),
        )
        assertEquals(GuardState.Idle, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }
}
