package dev.visalan.instastopper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GuardEngineTest {
    private var now = 1_000L
    private val engine = GuardEngine({ now }, Random(42))
    private val blocked = GuardState.Blocked("I am choosing to waste my evening")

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

    private fun newBlock(): GuardState.Blocked =
        run(GuardState.Idle, GuardEvent.ReelScreenShown).first as GuardState.Blocked

    private fun newPass(): GuardState.Passed {
        val b = newBlock()
        return run(b, GuardEvent.PhraseSubmitted(b.phrase)).first as GuardState.Passed
    }

    @Test fun reelShownBlocksAndTakesAudioFocus() {
        val (state, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown)
        val phrase = (state as GuardState.Blocked).phrase
        assertTrue(phrase in Phrases.all)
        assertEquals(listOf(GuardEffect.ShowOverlay(phrase), GuardEffect.RequestAudioFocus), effects)
    }

    @Test fun repeatedReelShownWhileBlockedDoesNothing() {
        val (state, effects) = run(blocked, GuardEvent.ReelScreenShown)
        assertEquals(blocked, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun leaveHidesOverlayReleasesFocusAndPressesBack() {
        val (state, effects) = run(blocked, GuardEvent.LeaveTapped)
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
        var state: GuardState = blocked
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
        val (state, effects) = run(blocked, GuardEvent.ReelScreenGone)
        assertEquals(GuardState.Idle, state)
        assertEquals(listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus), effects)
    }

    @Test fun leavingInstagramOrScreenOffClearsBlock() {
        for (event in listOf(GuardEvent.InstagramLeftForeground, GuardEvent.ScreenOff)) {
            val (state, effects) = run(blocked, event)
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
            GuardEvent.PhraseSubmitted("anything"),
            GuardEvent.Tick(5),
        )
        assertEquals(GuardState.Idle, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun wrongPhraseIsRejectedAndOverlayStays() {
        val b = newBlock()
        val (state, effects) = run(b, GuardEvent.PhraseSubmitted("nope"))
        assertEquals(b, state)
        assertEquals(listOf(GuardEffect.ShowPhraseError), effects)
    }

    @Test fun correctPhraseGrantsFiveMinutePass() {
        val b = newBlock()
        val (state, effects) = run(b, GuardEvent.PhraseSubmitted(b.phrase))
        val until = now + 5 * 60 * 1000L
        assertEquals(GuardState.Passed(until, reelShowing = true), state)
        assertEquals(
            listOf(
                GuardEffect.HideOverlay,
                GuardEffect.ReleaseAudioFocus,
                GuardEffect.PersistGuardState(until),
            ),
            effects,
        )
    }

    @Test fun passHoldsAcrossLeaveAndReturn() {
        val passed = newPass()
        now += 60_000
        val (state, effects) = run(
            passed,
            GuardEvent.ReelScreenGone,
            GuardEvent.InstagramLeftForeground,
            GuardEvent.ReelScreenShown,
            GuardEvent.Tick(now),
        )
        assertEquals(GuardState.Passed(passed.until, reelShowing = true), state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun overlayReturnsWithNewPhraseOnExpiryMidReel() {
        val passed = newPass()
        now = passed.until
        val (state, effects) = run(passed, GuardEvent.Tick(now))
        val phrase = (state as GuardState.Blocked).phrase
        assertEquals(listOf(GuardEffect.ShowOverlay(phrase), GuardEffect.RequestAudioFocus), effects)
    }

    @Test fun expiryWithoutReelOnScreenDoesNotBlock() {
        val passed = newPass()
        val (gone, _) = run(passed, GuardEvent.ReelScreenGone)
        now = passed.until + 1
        val (state, effects) = run(gone, GuardEvent.Tick(now))
        assertEquals(GuardState.Idle, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun returningToReelAfterExpiryBlocks() {
        val passed = newPass()
        val (gone, _) = run(passed, GuardEvent.ReelScreenGone)
        now = passed.until + 1
        val (state, _) = run(gone, GuardEvent.ReelScreenShown)
        assertTrue(state is GuardState.Blocked)
    }

    @Test fun newPassNeedsANewlyDrawnPhraseDifferentFromTheLast() {
        var last = ""
        repeat(50) {
            val first = newBlock()
            assertNotEquals(last, first.phrase)
            val passed = run(first, GuardEvent.PhraseSubmitted(first.phrase)).first as GuardState.Passed
            now = passed.until
            val next = run(passed, GuardEvent.Tick(now)).first as GuardState.Blocked
            assertNotEquals(first.phrase, next.phrase)
            last = next.phrase
            run(next, GuardEvent.ReelScreenGone)
        }
    }

    @Test fun phraseMatchIgnoresCaseAndWhitespace() {
        val (state, _) = run(blocked, GuardEvent.PhraseSubmitted("  i AM   choosing to  waste my evening \n"))
        assertTrue(state is GuardState.Passed)
    }

    @Test fun phrasesAreWithinSpec() {
        assertTrue(Phrases.all.size in 14..16)
        for (p in Phrases.all) {
            assertTrue(p, p.split(" ").size in 5..9)
            assertTrue(p, p.all { it.code in 32..126 })
        }
    }
}
