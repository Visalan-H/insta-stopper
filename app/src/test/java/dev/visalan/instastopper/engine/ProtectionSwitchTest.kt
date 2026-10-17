package dev.visalan.instastopper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ProtectionSwitchTest {
    private var now = 1_000L
    private fun switch(initial: Protection = Protection.Active) =
        ProtectionSwitch({ now }, Random(1), initial)

    private fun ProtectionSwitch.toPhrase(): String {
        start()
        now += 10_000
        tick()
        return (flow as OffFlow.PhraseEntry).phrase
    }

    private fun ProtectionSwitch.toChoice() {
        submitPhrase(toPhrase())
    }

    @Test fun startsActiveAndIdle() {
        val s = switch()
        assertEquals(Protection.Active, s.protection)
        assertEquals(OffFlow.Idle, s.flow)
    }

    @Test fun startBeginsCountdown() {
        val s = switch()
        s.start()
        assertEquals(OffFlow.Countdown(11_000L), s.flow)
    }

    @Test fun countdownCannotBeSkipped() {
        val s = switch()
        s.start()
        now += 9_999
        s.tick()
        assertTrue(s.flow is OffFlow.Countdown)
        assertFalse(s.submitPhrase("anything"))
        s.choosePause()
        s.chooseOff()
        assertEquals(Protection.Active, s.protection)
        assertTrue(s.flow is OffFlow.Countdown)
    }

    @Test fun countdownEndsAfterTenSeconds() {
        val s = switch()
        s.start()
        now += 10_000
        s.tick()
        assertTrue(s.flow is OffFlow.PhraseEntry)
    }

    @Test fun cancelResetsAndRestartNeedsFullCountdown() {
        val s = switch()
        s.start()
        now += 8_000
        s.cancel()
        assertEquals(OffFlow.Idle, s.flow)
        s.start()
        now += 5_000
        s.tick()
        assertTrue(s.flow is OffFlow.Countdown)
    }

    @Test fun cancelDuringPhraseEntryResets() {
        val s = switch()
        s.toPhrase()
        s.cancel()
        assertEquals(OffFlow.Idle, s.flow)
    }

    @Test fun wrongPhraseKeepsEntry() {
        val s = switch()
        val phrase = s.toPhrase()
        assertFalse(s.submitPhrase("nope"))
        assertEquals(OffFlow.PhraseEntry(phrase), s.flow)
    }

    @Test fun rightPhraseMovesToChoiceDespiteCaseAndSpaces() {
        val s = switch()
        val phrase = s.toPhrase()
        assertTrue(s.submitPhrase("  ${phrase.uppercase()}  "))
        assertEquals(OffFlow.Choice, s.flow)
    }

    @Test fun choosePauseLastsOneHour() {
        val s = switch()
        s.toChoice()
        val chosenAt = now
        s.choosePause()
        assertEquals(Protection.Paused(chosenAt + 3_600_000L), s.protection)
        assertEquals(OffFlow.Idle, s.flow)
    }

    @Test fun chooseOffTurnsOff() {
        val s = switch()
        s.toChoice()
        s.chooseOff()
        assertEquals(Protection.Off, s.protection)
        assertEquals(OffFlow.Idle, s.flow)
    }

    @Test fun pauseExpiryReturnsToActive() {
        val s = switch()
        s.toChoice()
        s.choosePause()
        now += 3_599_999
        assertTrue(s.protection is Protection.Paused)
        now += 1
        assertEquals(Protection.Active, s.protection)
    }

    @Test fun turnOnIsInstantFromOffAndPaused() {
        val off = switch(Protection.Off)
        off.turnOn()
        assertEquals(Protection.Active, off.protection)
        val paused = switch(Protection.Paused(now + 5_000))
        paused.turnOn()
        assertEquals(Protection.Active, paused.protection)
    }

    @Test fun cannotStartWhileOffOrPaused() {
        val s = switch(Protection.Off)
        s.start()
        assertEquals(OffFlow.Idle, s.flow)
    }

    @Test fun expiredPausedInitialCountsAsActive() {
        assertEquals(Protection.Active, switch(Protection.Paused(500L)).protection)
    }
}
