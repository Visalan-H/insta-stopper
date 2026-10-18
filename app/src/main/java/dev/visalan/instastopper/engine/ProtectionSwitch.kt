package dev.visalan.instastopper.engine

import kotlin.random.Random

sealed interface Protection {
    data object Active : Protection
    data class Paused(val until: Long) : Protection
    data object Off : Protection

    /** A pause that has run out counts as Active again. */
    fun effective(now: Long): Protection =
        if (this is Paused && until <= now) Active else this
}

sealed interface OffFlow {
    data object Idle : OffFlow
    data class Countdown(val endsAt: Long) : OffFlow
    data class PhraseEntry(val phrase: String) : OffFlow
    data object Choice : OffFlow
}

/**
 * The off switch. Turning protection off takes a countdown, a typed phrase and a choice.
 * Turning it back on is instant. Drive it from the UI; read [protection] and [flow].
 */
class ProtectionSwitch(
    private val clock: () -> Long,
    private val random: Random = Random.Default,
    initial: Protection = Protection.Active,
    private val countdownMs: Long = COUNTDOWN_MS,
    private val pauseMs: Long = PAUSE_MS,
) {
    private var mode: Protection = initial

    var flow: OffFlow = OffFlow.Idle
        private set

    val protection: Protection get() = mode.effective(clock())

    /** Begins the countdown. Only works while protection is Active. */
    fun start() {
        if (protection != Protection.Active) return
        flow = OffFlow.Countdown(clock() + countdownMs)
    }

    /** The user left the screen. */
    fun cancel() {
        flow = OffFlow.Idle
    }

    /** Moves the countdown on. Call it about once a second. */
    fun tick() {
        val f = flow
        if (f is OffFlow.Countdown && clock() >= f.endsAt) {
            flow = OffFlow.PhraseEntry(Phrases.all.random(random))
        }
    }

    /** Returns true when the phrase was right and the flow moved to the choice. */
    fun submitPhrase(typed: String): Boolean {
        val f = flow as? OffFlow.PhraseEntry ?: return false
        if (!Phrases.matches(typed, f.phrase)) return false
        flow = OffFlow.Choice
        return true
    }

    fun choosePause() {
        if (flow != OffFlow.Choice) return
        mode = Protection.Paused(clock() + pauseMs)
        flow = OffFlow.Idle
    }

    fun chooseOff() {
        if (flow != OffFlow.Choice) return
        mode = Protection.Off
        flow = OffFlow.Idle
    }

    fun turnOn() {
        mode = Protection.Active
        flow = OffFlow.Idle
    }

    companion object {
        const val COUNTDOWN_MS = 10_000L
        const val PAUSE_MS = 60 * 60 * 1000L
    }
}
