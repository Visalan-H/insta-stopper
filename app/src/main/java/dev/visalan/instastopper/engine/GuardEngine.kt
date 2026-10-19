package dev.visalan.instastopper.engine

import dev.visalan.instastopper.stats.StatKind
import kotlin.random.Random

fun interface Clock {
    fun nowMs(): Long
}

sealed interface GuardEvent {
    data object ReelScreenShown : GuardEvent
    data object ReelScreenGone : GuardEvent
    data object InstagramLeftForeground : GuardEvent
    data object ScreenOff : GuardEvent
    data object LeaveTapped : GuardEvent
    data object ReadTapped : GuardEvent
    data class PhraseSubmitted(val text: String) : GuardEvent
    data class Tick(val now: Long) : GuardEvent
}

sealed interface GuardEffect {
    data class ShowOverlay(val phrase: String) : GuardEffect
    data object HideOverlay : GuardEffect
    data object PressBack : GuardEffect
    data object PressHome : GuardEffect
    data object OpenBook : GuardEffect
    data object RequestAudioFocus : GuardEffect
    data object ReleaseAudioFocus : GuardEffect
    data object ShowPhraseError : GuardEffect
    data class PersistGuardState(val passUntil: Long) : GuardEffect
    data class RecordStat(val kind: StatKind, val at: Long) : GuardEffect
    data class ReelSessionStarted(val at: Long) : GuardEffect
    data class ReelSessionEnded(val at: Long) : GuardEffect
}

sealed interface GuardState {
    data object Idle : GuardState

    /** A reel is up and the overlay is showing. The user must type [phrase] to keep watching. */
    data class Blocked(val phrase: String) : GuardState

    /** Leave was tapped. Back was pressed [backAttempts] times, the last at [lastBackAt]. */
    data class Leaving(val backAttempts: Int, val lastBackAt: Long) : GuardState

    /** Read book was tapped at [at]. The reader is starting. A reel still up after the timeout means it failed. */
    data class OpeningBook(val at: Long) : GuardState

    /** A typed phrase bought time until [until]. [reelShowing] says whether a reel is on screen now. */
    data class Passed(val until: Long, val reelShowing: Boolean) : GuardState
}

data class Transition(val state: GuardState, val effects: List<GuardEffect> = emptyList())

class GuardEngine(
    private val clock: Clock,
    private val random: Random = Random.Default,
) {
    private var lastPhrase: String? = null
    private var sessionOpen = false

    fun handle(state: GuardState, event: GuardEvent): Transition {
        val t = step(state, event)
        val extra = statEffects(state, event, t)
        return if (extra.isEmpty()) t else t.copy(effects = t.effects + extra)
    }

    private fun statEffects(before: GuardState, event: GuardEvent, after: Transition): List<GuardEffect> {
        val now = clock.nowMs()
        val out = mutableListOf<GuardEffect>()
        if (event == GuardEvent.ReelScreenShown && !sessionOpen) {
            sessionOpen = true
            out += GuardEffect.ReelSessionStarted(now)
        }
        if (after.effects.any { it is GuardEffect.ShowOverlay }) {
            out += GuardEffect.RecordStat(StatKind.BLOCKED, now)
        }
        if (before is GuardState.Blocked && event == GuardEvent.LeaveTapped) {
            out += GuardEffect.RecordStat(StatKind.LEFT, now)
        }
        if (before is GuardState.Blocked && event == GuardEvent.ReadTapped) {
            out += GuardEffect.RecordStat(StatKind.READ_INSTEAD, now)
        }
        if (before is GuardState.Blocked && event is GuardEvent.PhraseSubmitted &&
            after.state is GuardState.Passed
        ) {
            out += GuardEffect.RecordStat(StatKind.TYPED_PAST, now)
        }
        val ends = event == GuardEvent.ReelScreenGone ||
            event == GuardEvent.InstagramLeftForeground ||
            event == GuardEvent.ScreenOff
        if (ends && sessionOpen) {
            sessionOpen = false
            out += GuardEffect.ReelSessionEnded(now)
        }
        return out
    }

    private fun step(state: GuardState, event: GuardEvent): Transition = when (state) {
        GuardState.Idle -> whenIdle(state, event)
        is GuardState.Blocked -> whenBlocked(state, event)
        is GuardState.Leaving -> whenLeaving(state, event)
        is GuardState.OpeningBook -> whenOpeningBook(state, event)
        is GuardState.Passed -> whenPassed(state, event)
    }

    private fun block(): Transition {
        val phrase = nextPhrase()
        return Transition(
            GuardState.Blocked(phrase),
            listOf(GuardEffect.ShowOverlay(phrase), GuardEffect.RequestAudioFocus),
        )
    }

    private fun nextPhrase(): String {
        val choices = Phrases.all.filter { it != lastPhrase }
        return choices[random.nextInt(choices.size)].also { lastPhrase = it }
    }

    private fun whenIdle(state: GuardState, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown -> block()
        else -> Transition(state)
    }

    private fun whenBlocked(state: GuardState.Blocked, event: GuardEvent): Transition = when (event) {
        GuardEvent.LeaveTapped -> Transition(
            GuardState.Leaving(backAttempts = 1, lastBackAt = clock.nowMs()),
            // Keep audio focus until the reel is gone, or Instagram resumes the sound mid-exit.
            listOf(GuardEffect.HideOverlay, GuardEffect.PressBack),
        )
        GuardEvent.ReadTapped -> Transition(
            GuardState.OpeningBook(clock.nowMs()),
            // The library starts before the overlay goes, so the reel never shows in between.
            // Same as Leave, audio focus stays until Instagram is gone.
            listOf(GuardEffect.OpenBook, GuardEffect.HideOverlay),
        )
        is GuardEvent.PhraseSubmitted ->
            if (Phrases.matches(event.text, state.phrase)) {
                val until = clock.nowMs() + PASS_MS
                Transition(
                    GuardState.Passed(until, reelShowing = true),
                    listOf(
                        GuardEffect.HideOverlay,
                        GuardEffect.ReleaseAudioFocus,
                        GuardEffect.PersistGuardState(until),
                    ),
                )
            } else {
                Transition(state, listOf(GuardEffect.ShowPhraseError))
            }
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(
            GuardState.Idle,
            listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus),
        )
        else -> Transition(state)
    }

    private fun whenPassed(state: GuardState.Passed, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown ->
            if (clock.nowMs() >= state.until) block() else Transition(state.copy(reelShowing = true))
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(state.copy(reelShowing = false))
        is GuardEvent.Tick ->
            if (event.now < state.until) Transition(state)
            else if (state.reelShowing) block()
            else Transition(GuardState.Idle)
        else -> Transition(state)
    }

    private fun whenLeaving(state: GuardState.Leaving, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown -> retryBack(state)
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(GuardState.Idle, listOf(GuardEffect.ReleaseAudioFocus))
        else -> Transition(state)
    }

    private fun whenOpeningBook(state: GuardState.OpeningBook, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown ->
            if (clock.nowMs() - state.at < OPEN_BOOK_TIMEOUT_MS) {
                Transition(state)
            } else {
                // The reader never came up. Leave the reel the usual way.
                Transition(
                    GuardState.Leaving(backAttempts = 1, lastBackAt = clock.nowMs()),
                    listOf(GuardEffect.PressBack),
                )
            }
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(GuardState.Idle, listOf(GuardEffect.ReleaseAudioFocus))
        else -> Transition(state)
    }

    private fun retryBack(state: GuardState.Leaving): Transition {
        val now = clock.nowMs()
        // The screen has not had time to react to the last Back yet.
        if (now - state.lastBackAt < BACK_SETTLE_MS) return Transition(state)
        return if (state.backAttempts >= MAX_BACK_ATTEMPTS) {
            Transition(GuardState.Idle, listOf(GuardEffect.PressHome, GuardEffect.ReleaseAudioFocus))
        } else {
            Transition(
                GuardState.Leaving(state.backAttempts + 1, now),
                listOf(GuardEffect.PressBack),
            )
        }
    }

    companion object {
        const val MAX_BACK_ATTEMPTS = 3
        const val BACK_SETTLE_MS = 400L
        const val OPEN_BOOK_TIMEOUT_MS = 2_000L
        const val PASS_MS = 5 * 60 * 1000L
    }
}
