package dev.visalan.instastopper.engine

fun interface Clock {
    fun nowMs(): Long
}

sealed interface GuardEvent {
    data object ReelScreenShown : GuardEvent
    data object ReelScreenGone : GuardEvent
    data object InstagramLeftForeground : GuardEvent
    data object ScreenOff : GuardEvent
    data object LeaveTapped : GuardEvent
    data class Tick(val now: Long) : GuardEvent
}

sealed interface GuardEffect {
    data object ShowOverlay : GuardEffect
    data object HideOverlay : GuardEffect
    data object PressBack : GuardEffect
    data object PressHome : GuardEffect
    data object RequestAudioFocus : GuardEffect
    data object ReleaseAudioFocus : GuardEffect
}

sealed interface GuardState {
    data object Idle : GuardState

    /** A reel is up and the overlay is showing. */
    data object Blocked : GuardState

    /** Leave was tapped. Back was pressed [backAttempts] times, the last at [lastBackAt]. */
    data class Leaving(val backAttempts: Int, val lastBackAt: Long) : GuardState
}

data class Transition(val state: GuardState, val effects: List<GuardEffect> = emptyList())

class GuardEngine(private val clock: Clock) {

    fun handle(state: GuardState, event: GuardEvent): Transition = when (state) {
        GuardState.Idle -> whenIdle(state, event)
        GuardState.Blocked -> whenBlocked(state, event)
        is GuardState.Leaving -> whenLeaving(state, event)
    }

    private fun whenIdle(state: GuardState, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown -> Transition(
            GuardState.Blocked,
            listOf(GuardEffect.ShowOverlay, GuardEffect.RequestAudioFocus),
        )
        else -> Transition(state)
    }

    private fun whenBlocked(state: GuardState, event: GuardEvent): Transition = when (event) {
        GuardEvent.LeaveTapped -> Transition(
            GuardState.Leaving(backAttempts = 1, lastBackAt = clock.nowMs()),
            listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus, GuardEffect.PressBack),
        )
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(
            GuardState.Idle,
            listOf(GuardEffect.HideOverlay, GuardEffect.ReleaseAudioFocus),
        )
        else -> Transition(state)
    }

    private fun whenLeaving(state: GuardState.Leaving, event: GuardEvent): Transition = when (event) {
        GuardEvent.ReelScreenShown -> retryBack(state)
        GuardEvent.ReelScreenGone,
        GuardEvent.InstagramLeftForeground,
        GuardEvent.ScreenOff -> Transition(GuardState.Idle)
        else -> Transition(state)
    }

    private fun retryBack(state: GuardState.Leaving): Transition {
        val now = clock.nowMs()
        // The screen has not had time to react to the last Back yet.
        if (now - state.lastBackAt < BACK_SETTLE_MS) return Transition(state)
        return if (state.backAttempts >= MAX_BACK_ATTEMPTS) {
            Transition(GuardState.Idle, listOf(GuardEffect.PressHome))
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
    }
}
