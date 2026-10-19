package dev.visalan.instastopper.library

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Builds library.db the way each old release left it, then opens it with the current code.
 * Room checks the migrated schema against the entities on open, so a wrong migration fails here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: LibraryDatabase? = null

    @Before fun clean() {
        context.deleteDatabase(LibraryDatabase.NAME)
    }

    @After fun close() {
        db?.close()
        context.deleteDatabase(LibraryDatabase.NAME)
    }

    @Test fun `version 1 without lastSeenAt gains the column and keeps progress`() {
        seed(version = 1, withLastSeen = false)
        val dao = open()
        val book = runBlocking { dao.book(URI) }!!
        assertEquals(41, book.lastPage)
        assertEquals(0.5f, book.lastPageOffset, 0f)
        val session = runBlocking { dao.readingSessionsOverlapping(0, Long.MAX_VALUE).first() }.single()
        assertEquals(START, session.lastSeenAt)
    }

    @Test fun `version 1 that already had lastSeenAt keeps its value`() {
        seed(version = 1, withLastSeen = true)
        val dao = open()
        val session = runBlocking { dao.readingSessionsOverlapping(0, Long.MAX_VALUE).first() }.single()
        assertEquals(LAST_SEEN, session.lastSeenAt)
    }

    @Test fun `version 2 titles from raw file names get cleaned`() {
        seed(version = 2, withLastSeen = true, title = "deep_work_rules")
        val dao = open()
        assertEquals("Deep Work Rules", runBlocking { dao.book(URI) }!!.title)
    }

    private fun open(): LibraryDao = LibraryDatabase.open(context).also { db = it }.dao()

    private fun seed(version: Int, withLastSeen: Boolean, title: String = "Deep Work") {
        val file = context.getDatabasePath(LibraryDatabase.NAME).apply { parentFile?.mkdirs() }
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(
            "CREATE TABLE `book` (`uri` TEXT NOT NULL, `title` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, " +
                "`lastPage` INTEGER NOT NULL, `lastPageOffset` REAL NOT NULL, `addedAt` INTEGER NOT NULL, " +
                "`lastOpenedAt` INTEGER, PRIMARY KEY(`uri`))",
        )
        val lastSeenColumn = if (withLastSeen) ", `lastSeenAt` INTEGER NOT NULL" else ""
        raw.execSQL(
            "CREATE TABLE `reading_session` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`bookUri` TEXT NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER$lastSeenColumn)",
        )
        raw.execSQL("INSERT INTO book VALUES (?, ?, 120, 41, 0.5, 1000, 2000)", arrayOf<Any>(URI, title))
        if (withLastSeen) {
            raw.execSQL("INSERT INTO reading_session VALUES (1, ?, $START, $END, $LAST_SEEN)", arrayOf<Any>(URI))
        } else {
            raw.execSQL("INSERT INTO reading_session VALUES (1, ?, $START, $END)", arrayOf<Any>(URI))
        }
        raw.version = version
        raw.close()
    }

    private companion object {
        const val URI = "content://books/1"
        const val START = 10_000L
        const val LAST_SEEN = 40_000L
        const val END = 50_000L
    }
}
