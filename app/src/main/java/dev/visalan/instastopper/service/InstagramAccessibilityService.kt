package dev.visalan.instastopper.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import dev.visalan.instastopper.BuildConfig
import dev.visalan.instastopper.MainActivity
import dev.visalan.instastopper.audio.AudioFocusController
import dev.visalan.instastopper.detector.ReelDetector
import dev.visalan.instastopper.engine.GuardEffect
import dev.visalan.instastopper.engine.GuardEngine
import dev.visalan.instastopper.engine.GuardEvent
import dev.visalan.instastopper.engine.GuardState
import dev.visalan.instastopper.engine.PersistedGuard
import dev.visalan.instastopper.engine.Protection
import dev.visalan.instastopper.overlay.BlockOverlay
import dev.visalan.instastopper.persistence.GuardStore
import dev.visalan.instastopper.snapshot.NodeInfoAdapter
import dev.visalan.instastopper.snapshot.scrubbed
import dev.visalan.instastopper.stats.StatsDatabase
import dev.visalan.instastopper.stats.StatsRecorder
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class InstagramAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val engine = GuardEngine(clock = { System.currentTimeMillis() })
    private var state: GuardState = GuardState.Idle
    private var protection: Protection = Protection.Active
    private lateinit var overlay: BlockOverlay
    private lateinit var audioFocus: AudioFocusController
    private lateinit var guardStore: GuardStore
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var stats: StatsRecorder

    /** One thread keeps stat writes in the order the engine emitted them. */
    private val statsExecutor = Executors.newSingleThreadExecutor()

    /** Writes that arrive after shutdown are dropped, since the service is already gone. */
    private fun statsWrite(block: suspend () -> Unit) {
        try {
            statsExecutor.execute { runBlocking { block() } }
        } catch (_: RejectedExecutionException) {
        }
    }

    private var evaluatePending = false
    private val evaluateRunnable = Runnable {
        evaluatePending = false
        evaluate()
    }

    private val hideOverlayRunnable = Runnable { overlay.hide() }

    private var instagramForeground = false
    private var ticking = false

    /**
     * Lets a pass that runs out mid-reel bring the overlay back. It also re-checks the screen,
     * because the service hears nothing once you switch to another app, so leaving Instagram
     * would otherwise keep a reel session open.
     */
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!guarding()) {
                ticking = false
                return
            }
            evaluate()
            if (!instagramForeground) {
                ticking = false
                return
            }
            val now = System.currentTimeMillis()
            dispatch(GuardEvent.Tick(now))
            statsWrite { stats.heartbeat(now) }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun updateTicking(foreground: Boolean) {
        instagramForeground = foreground
        if (foreground && !ticking) {
            ticking = true
            handler.postDelayed(tickRunnable, TICK_MS)
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            dispatch(GuardEvent.ScreenOff)
        }
    }

    private val dumpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            dumpCurrentScreen()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = BlockOverlay(
            this,
            onLeave = { dispatch(GuardEvent.LeaveTapped) },
            onRead = { dispatch(GuardEvent.ReadTapped) },
            onSubmit = { dispatch(GuardEvent.PhraseSubmitted(it)) },
        )
        audioFocus = AudioFocusController(this)
        guardStore = GuardStore(this)
        stats = StatsRecorder(StatsDatabase.get(this).dao())
        statsWrite { stats.recoverAbandonedSessions() }
        loadPersistedGuard()
        observeProtection()
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        if (BuildConfig.DEBUG) {
            val filter = IntentFilter(ACTION_DUMP)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(dumpReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(dumpReceiver, filter)
            }
            Log.i(TAG, "Debug dump ready. Send broadcast $ACTION_DUMP")
        }
    }

    /** While paused or off, drop every event and clear anything already on screen. */
    private fun suspendGuard() {
        // Run a leave through the engine first, so an open reel session gets closed and recorded.
        if (::stats.isInitialized) {
            engine.handle(state, GuardEvent.InstagramLeftForeground).effects
                .filterIsInstance<GuardEffect.ReelSessionEnded>()
                .forEach(::perform)
        }
        state = GuardState.Idle
        if (::overlay.isInitialized) overlay.hide()
        if (::audioFocus.isInitialized) audioFocus.release()
    }

    private fun observeProtection() {
        ioScope.launch {
            guardStore.protection.collect { mode ->
                handler.post {
                    protection = mode
                    if (mode.effective(System.currentTimeMillis()) != Protection.Active) suspendGuard()
                }
            }
        }
    }

    /** Resume an unexpired pass after a restart. Only seeds while the engine is still idle. */
    private fun loadPersistedGuard() {
        ioScope.launch {
            val seeded = guardStore.load().initialState(System.currentTimeMillis())
            handler.post { if (state == GuardState.Idle) state = seeded }
        }
    }

    override fun onDestroy() {
        // Stop the protection collector first, so it cannot post more work behind the cleanup.
        ioScope.cancel()
        handler.removeCallbacksAndMessages(null)
        if (::stats.isInitialized) {
            val now = System.currentTimeMillis()
            statsWrite { stats.endSession(now) }
        }
        statsExecutor.shutdown()
        instagramForeground = false
        if (::overlay.isInitialized) overlay.hide()
        if (::audioFocus.isInitialized) audioFocus.release()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: IllegalArgumentException) {
        }
        if (BuildConfig.DEBUG) {
            try {
                unregisterReceiver(dumpReceiver)
            } catch (_: IllegalArgumentException) {
            }
        }
        super.onDestroy()
    }

    /**
     * Throttle, not debounce. A playing reel fires content changes non-stop, so a debounce that
     * restarts on every event might never run.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || evaluatePending) return
        // Paused or off, there is nothing to guard, so the screen is not read at all.
        if (!guarding()) return
        scheduleEvaluate(THROTTLE_MS)
    }

    private fun guarding() = protection.effective(System.currentTimeMillis()) == Protection.Active

    private fun scheduleEvaluate(delayMs: Long) {
        handler.removeCallbacks(evaluateRunnable)
        handler.postDelayed(evaluateRunnable, delayMs)
        evaluatePending = true
    }

    /** Looks at the screen and feeds the engine what it sees. */
    @Suppress("DEPRECATION") // recycle() still matters on API 26 to 32
    private fun evaluate() {
        val root = rootInActiveWindow
        // While the phrase field has focus, the active window is our own overlay, not a sign Instagram left.
        if (root?.packageName?.toString() == packageName) {
            root.recycle()
            // Without the overlay up, our own app is in front, for example after Read book. Instagram is gone,
            // so end any Reel session and stop the tick until Instagram returns.
            if (!overlay.isShowing) {
                updateTicking(false)
                dispatch(GuardEvent.InstagramLeftForeground)
            }
            return
        }
        val event = if (root == null || root.packageName?.toString() != INSTAGRAM_PACKAGE) {
            // The service only hears Instagram, so no Instagram window means it left.
            GuardEvent.InstagramLeftForeground
        } else {
            try {
                val reel = ReelDetector.isReel(root.packageName?.toString()) { id ->
                    val found = root.findAccessibilityNodeInfosByViewId(id)
                    val visible = found.any { it.isVisibleToUser }
                    found.forEach { it.recycle() }
                    visible
                }
                if (reel) GuardEvent.ReelScreenShown else GuardEvent.ReelScreenGone
            } finally {
                root.recycle()
            }
        }
        updateTicking(event != GuardEvent.InstagramLeftForeground)
        dispatch(event)
    }

    private fun dispatch(event: GuardEvent) {
        if (!guarding()) {
            suspendGuard()
            return
        }
        val transition = engine.handle(state, event)
        state = transition.state
        transition.effects.forEach(::perform)
    }

    private fun perform(effect: GuardEffect) {
        when (effect) {
            is GuardEffect.ShowOverlay -> {
                handler.removeCallbacks(hideOverlayRunnable)
                overlay.show(effect.phrase)
            }
            GuardEffect.ShowPhraseError -> overlay.showError()
            is GuardEffect.PersistGuardState ->
                ioScope.launch { guardStore.save(PersistedGuard(effect.passUntil)) }
            // During Read book the overlay stays up while the library starts, so the reel never shows.
            GuardEffect.HideOverlay ->
                if (state is GuardState.OpeningBook) handler.postDelayed(hideOverlayRunnable, BOOK_HANDOFF_MS)
                else overlay.hide()
            GuardEffect.RequestAudioFocus -> audioFocus.request()
            GuardEffect.ReleaseAudioFocus -> audioFocus.release()
            GuardEffect.PressBack -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                // Look again once the screen has had time to change.
                scheduleEvaluate(RECHECK_MS)
            }
            GuardEffect.PressHome -> performGlobalAction(GLOBAL_ACTION_HOME)
            GuardEffect.OpenBook -> openBook()
            is GuardEffect.RecordStat -> statsWrite { stats.record(effect.kind, effect.at) }
            is GuardEffect.ReelSessionStarted -> statsWrite { stats.startSession(effect.at) }
            is GuardEffect.ReelSessionEnded -> statsWrite { stats.endSession(effect.at) }
        }
    }

    private fun openBook() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_LIBRARY, true).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not open the library", e)
        }
        // The engine falls back to leaving if a reel is still up by then.
        scheduleEvaluate(GuardEngine.OPEN_BOOK_TIMEOUT_MS + 100)
    }

    override fun onInterrupt() = Unit

    @Suppress("DEPRECATION") // recycle() still matters on API 26 to 32
    private fun dumpCurrentScreen() {
        val root = rootInActiveWindow
        if (root == null) {
            Log.w(TAG, "Dump skipped: no active window")
            return
        }
        try {
            val json = NodeInfoAdapter.toSnapshot(root).scrubbed().toJson()
            val dir = getExternalFilesDir(null) ?: filesDir
            val file = File(dir, "snapshot-${System.currentTimeMillis()}.json")
            file.writeText(json)
            Log.i(TAG, "Snapshot written to ${file.absolutePath}")
        } finally {
            root.recycle()
        }
    }

    companion object {
        const val ACTION_DUMP = "dev.visalan.instastopper.DUMP"
        private const val TAG = "InstaStopper"
        private const val INSTAGRAM_PACKAGE = "com.instagram.android"
        private const val THROTTLE_MS = 300L
        private const val RECHECK_MS = 600L
        private const val TICK_MS = 5_000L
        private const val BOOK_HANDOFF_MS = 400L
    }
}
