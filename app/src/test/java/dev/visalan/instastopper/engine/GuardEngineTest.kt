package dev.visalan.instastopper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import dev.visalan.instastopper.stats.StatKind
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
            effects += t.effects.filterNot { it is GuardEffect.RecordStat || it is GuardEffect.ReelSessionStarted || it is GuardEffect.ReelSessionEnded }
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

    @Test fun leaveHidesOverlayAndPressesBackButKeepsFocus() {
        val (state, effects) = run(blocked, GuardEvent.LeaveTapped)
        assertEquals(GuardState.Leaving(1, now), state)
        assertEquals(
            listOf(GuardEffect.HideOverlay, GuardEffect.PressBack),
            effects,
        )
    }

    @Test fun readTappedOpensBookBeforeHidingOverlayAndKeepsFocus() {
        val (state, effects) = run(blocked, GuardEvent.ReadTapped)
        assertEquals(GuardState.OpeningBook(now), state)
        assertEquals(listOf(GuardEffect.OpenBook, GuardEffect.HideOverlay), effects)
    }

    @Test fun reelShownBeforeTimeoutDoesNothingWhileOpeningBook() {
        val opening = GuardState.OpeningBook(now)
        now += GuardEngine.OPEN_BOOK_TIMEOUT_MS - 1
        val (state, effects) = run(opening, GuardEvent.ReelScreenShown)
        assertEquals(opening, state)
        assertEquals(emptyList<GuardEffect>(), effects)
    }

    @Test fun reelShownAfterTimeoutFallsBackToLeaving() {
        val opening = GuardState.OpeningBook(now)
        now += GuardEngine.OPEN_BOOK_TIMEOUT_MS
        val (state, effects) = run(opening, GuardEvent.ReelScreenShown)
        assertEquals(GuardState.Leaving(1, now), state)
        assertEquals(listOf<GuardEffect>(GuardEffect.PressBack), effects)
    }

    @Test fun fallbackLeavingRetriesBackLikeLeave() {
        val opening = GuardState.OpeningBook(now)
        now += GuardEngine.OPEN_BOOK_TIMEOUT_MS
        val (leaving, _) = run(opening, GuardEvent.ReelScreenShown)
        now += GuardEngine.BACK_SETTLE_MS
        val (state, effects) = run(leaving, GuardEvent.ReelScreenShown)
        assertEquals(GuardState.Leaving(2, now), state)
        assertEquals(listOf<GuardEffect>(GuardEffect.PressBack), effects)
    }

    @Test fun openingBookEndsInIdleAndReleasesFocus() {
        for (end in listOf(GuardEvent.ReelScreenGone, GuardEvent.InstagramLeftForeground, GuardEvent.ScreenOff)) {
            val (state, effects) = run(GuardState.OpeningBook(now), end)
            assertEquals("$end", GuardState.Idle, state)
            assertEquals("$end", listOf<GuardEffect>(GuardEffect.ReleaseAudioFocus), effects)
        }
    }

    @Test fun reelGoneAfterBackReleasesFocus() {
        val (state, effects) = run(GuardState.Leaving(1, now), GuardEvent.ReelScreenGone)
        assertEquals(GuardState.Idle, state)
        assertEquals(listOf(GuardEffect.ReleaseAudioFocus), effects)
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
        assertTrue(GuardEffect.PressHome in effects)
        assertEquals(GuardEffect.ReleaseAudioFocus, effects.last())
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

    @Test fun phraseMatchIgnoresPunctuation() {
        val withComma = GuardState.Blocked("Another reel will fix everything, surely")
        val (state, _) = run(withComma, GuardEvent.PhraseSubmitted("another reel will fix everything surely"))
        assertTrue(state is GuardState.Passed)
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

class GuardEngineStatsTest {
    private var now = 1_000L
    private val engine = GuardEngine({ now }, Random(42))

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

    private fun stats(effects: List<GuardEffect>) =
        effects.filter { it is GuardEffect.RecordStat || it is GuardEffect.ReelSessionStarted || it is GuardEffect.ReelSessionEnded }

    @Test fun blockRecordsBlockedAndStartsSession() {
        val (_, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown)
        assertEquals(
            listOf(GuardEffect.ReelSessionStarted(now), GuardEffect.RecordStat(StatKind.BLOCKED, now)),
            stats(effects),
        )
    }

    @Test fun leaveRecordsLeft() {
        val (_, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown, GuardEvent.LeaveTapped)
        assertTrue(GuardEffect.RecordStat(StatKind.LEFT, now) in effects)
    }

    @Test fun readTappedRecordsReadInsteadNotLeft() {
        val (_, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown, GuardEvent.ReadTapped)
        assertTrue(GuardEffect.RecordStat(StatKind.READ_INSTEAD, now) in effects)
        assertTrue(GuardEffect.RecordStat(StatKind.LEFT, now) !in effects)
    }

    @Test fun readTappedClosesSessionOnlyWhenInstagramLeaves() {
        val (_, afterTap) = run(GuardState.Idle, GuardEvent.ReelScreenShown, GuardEvent.ReadTapped)
        assertEquals(0, afterTap.count { it is GuardEffect.ReelSessionEnded })
        val (_, afterLeave) = run(GuardState.OpeningBook(now), GuardEvent.InstagramLeftForeground)
        assertEquals(1, afterLeave.count { it is GuardEffect.ReelSessionEnded })
    }

    @Test fun correctPhraseRecordsTypedPast() {
        val blocked = run(GuardState.Idle, GuardEvent.ReelScreenShown).first as GuardState.Blocked
        val (_, effects) = run(blocked, GuardEvent.PhraseSubmitted(blocked.phrase))
        assertEquals(listOf<GuardEffect>(GuardEffect.RecordStat(StatKind.TYPED_PAST, now)), stats(effects))
    }

    @Test fun wrongPhraseRecordsNothing() {
        val blocked = run(GuardState.Idle, GuardEvent.ReelScreenShown).first
        val (_, effects) = run(blocked, GuardEvent.PhraseSubmitted("nope"))
        assertEquals(emptyList<GuardEffect>(), stats(effects))
    }

    @Test fun sessionDoesNotDoubleStart() {
        val (_, effects) = run(GuardState.Idle, GuardEvent.ReelScreenShown, GuardEvent.ReelScreenShown)
        assertEquals(1, effects.count { it is GuardEffect.ReelSessionStarted })
    }

    @Test fun sessionStartsDuringPass() {
        val passed = GuardState.Passed(until = now + 100_000, reelShowing = false)
        val (_, effects) = run(passed, GuardEvent.ReelScreenShown)
        assertEquals(listOf<GuardEffect>(GuardEffect.ReelSessionStarted(now)), stats(effects))
    }

    @Test fun eachEndTriggerClosesSession() {
        for (end in listOf(GuardEvent.ReelScreenGone, GuardEvent.InstagramLeftForeground, GuardEvent.ScreenOff)) {
            val e = GuardEngine({ now }, Random(1))
            val shown = e.handle(GuardState.Idle, GuardEvent.ReelScreenShown)
            now += 5_000
            val t = e.handle(shown.state, end)
            assertTrue("$end", GuardEffect.ReelSessionEnded(now) in t.effects)
            assertEquals("$end again", 0, e.handle(t.state, end).effects.count { it is GuardEffect.ReelSessionEnded })
        }
    }

    @Test fun endWithoutOpenSessionEmitsNothing() {
        val (_, effects) = run(GuardState.Idle, GuardEvent.ReelScreenGone)
        assertEquals(emptyList<GuardEffect>(), stats(effects))
    }
}
