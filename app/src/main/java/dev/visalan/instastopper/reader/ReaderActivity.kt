package dev.visalan.instastopper.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import dev.visalan.instastopper.library.BookImporter
import androidx.lifecycle.lifecycleScope
import dev.visalan.instastopper.MainActivity
import dev.visalan.instastopper.library.LibraryDao
import dev.visalan.instastopper.library.LibraryDatabase
import dev.visalan.instastopper.library.ReadingSessionEntity
import dev.visalan.instastopper.ui.theme.InstaStopperTheme
import dev.visalan.instastopper.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Shows one PDF from the library and saves the reading position as you go.
 * Without [EXTRA_BOOK_URI] it opens the last book read. With no book read yet it opens the library.
 */
class ReaderActivity : ComponentActivity() {
    private sealed interface UiState {
        data object Loading : UiState
        data class Ready(val uri: String, val title: String, val book: PdfBook, val page: Int, val offset: Float) : UiState
        data class Failed(val uri: String) : UiState
    }

    private val executor = Executors.newSingleThreadExecutor { Thread(it, "pdf-render") }
    private val renderThread = executor.asCoroutineDispatcher()
    private val dao: LibraryDao by lazy { LibraryDatabase.get(this).dao() }
    private val prefs by lazy { ReaderPrefs(this) }

    private var state: UiState by mutableStateOf(UiState.Loading)
    private var resumed = false

    // Latest position of the open book, written from the UI and read on pause.
    private var currentUri: String? = null
    private var currentPage = 0
    private var currentOffset = 0f

    private var session: Deferred<Long>? = null
    private var heartbeat: Job? = null

    private var lastInteraction = 0L
    private var screenOn = false
    private var idleJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            InstaStopperTheme {
                val invert by prefs.invertPages.collectAsState(initial = true)
                when (val s = state) {
                    UiState.Loading -> Box(Modifier.fillMaxSize().background(Palette.Background), contentAlignment = Alignment.Center) {
                        // Big books take a moment while every page size is read.
                        Text("Opening...", color = Palette.TextSecondary)
                    }
                    is UiState.Ready -> key(s.book) {
                        ReaderScreen(
                            title = s.title,
                            book = s.book,
                            startPage = s.page,
                            startOffset = s.offset,
                            invert = invert,
                            onInvertChange = { v -> lifecycleScope.launch { prefs.setInvertPages(v) } },
                            onPosition = { p, o ->
                                currentPage = p
                                currentOffset = o
                            },
                            onSave = { p, o -> save(s.uri, p, o) },
                            onInteraction = ::onInteraction,
                            onBack = ::finish,
                        )
                    }
                    is UiState.Failed -> ReaderMessage(
                        text = "This book moved or was deleted.",
                        primaryLabel = "Remove from library",
                        onPrimary = {
                            appScope.launch { dao.remove(s.uri) }
                            BookImporter(this@ReaderActivity, dao).release(s.uri)
                            finish()
                        },
                        backLabel = "Back",
                        onBack = ::finish,
                    )
                }
            }
        }
        load(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        load(intent)
    }

    private fun load(intent: Intent) {
        flushProgress()
        endSession()
        currentUri = null
        val old = (state as? UiState.Ready)?.book
        state = UiState.Loading
        old?.close(executor)
        lifecycleScope.launch {
            val extra = intent.getStringExtra(EXTRA_BOOK_URI)
            val entity = if (extra != null) dao.book(extra) else dao.lastOpened()
            val uri = extra ?: entity?.uri
            if (uri == null) {
                startActivity(Intent(this@ReaderActivity, MainActivity::class.java))
                finish()
                return@launch
            }
            val book = try {
                PdfBook.open(this@ReaderActivity, Uri.parse(uri), renderThread)
            } catch (e: Exception) {
                state = UiState.Failed(uri)
                return@launch
            }
            val page = ReaderMath.clampPage(entity?.lastPage ?: 0, book.pageCount)
            val offset = entity?.lastPageOffset ?: 0f
            currentUri = uri
            currentPage = page
            currentOffset = offset
            // Opening counts as reading, so the book becomes the last one read.
            save(uri, page, offset)
            state = UiState.Ready(uri, entity?.title ?: uri.substringAfterLast('/'), book, page, offset)
            if (resumed) startSession(uri)
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        currentUri?.let { startSession(it) }
        onInteraction()
    }

    override fun onPause() {
        resumed = false
        flushProgress()
        endSession()
        idleJob?.cancel()
        screenOn = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onDestroy() {
        (state as? UiState.Ready)?.book?.close(executor)
        executor.shutdown()
        super.onDestroy()
    }

    private fun save(uri: String, page: Int, offset: Float) {
        val at = System.currentTimeMillis()
        appScope.launch { dao.saveProgress(uri, page, offset, at) }
    }

    private fun flushProgress() {
        val uri = currentUri ?: return
        save(uri, currentPage, currentOffset)
    }

    private fun startSession(uri: String) {
        if (session != null) return
        val start = System.currentTimeMillis()
        val opened = appScope.async {
            // No session is open here, so any open row was left by a killed app.
            dao.closeAbandonedReadingSessions()
            dao.insertReadingSession(ReadingSessionEntity(bookUri = uri, startAt = start, endAt = null))
        }
        session = opened
        heartbeat = lifecycleScope.launch {
            val id = opened.await()
            while (true) {
                delay(HEARTBEAT_MS)
                val now = System.currentTimeMillis()
                appScope.launch { dao.touchReadingSession(id, now) }
            }
        }
    }

    private fun endSession() {
        heartbeat?.cancel()
        heartbeat = null
        val open = session ?: return
        session = null
        val end = System.currentTimeMillis()
        appScope.launch { dao.endReadingSession(open.await(), end) }
    }

    /** Keeps the screen on, and lets it sleep after three minutes without a scroll or tap. */
    private fun onInteraction() {
        lastInteraction = System.currentTimeMillis()
        if (screenOn || !resumed) return
        screenOn = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        idleJob = lifecycleScope.launch {
            while (true) {
                val left = ScreenOnPolicy.remainingMs(System.currentTimeMillis(), lastInteraction)
                if (left <= 0L) break
                delay(left)
            }
            screenOn = false
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    companion object {
        const val EXTRA_BOOK_URI = "book_uri"
        private const val HEARTBEAT_MS = 30_000L

        /** Writes outlive the activity, so a save on pause is not cancelled by finish. */
        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Pass null to continue the last book read. */
        fun intent(context: Context, bookUri: String? = null): Intent =
            Intent(context, ReaderActivity::class.java).apply {
                if (bookUri != null) putExtra(EXTRA_BOOK_URI, bookUri)
            }
    }
}
