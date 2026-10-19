package dev.visalan.instastopper.library

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** A PDF the user added. [uri] is a document URI the app holds a persistable read grant for. */
@Entity(tableName = "book")
data class BookEntity(
    @PrimaryKey val uri: String,
    val title: String,
    val pageCount: Int,
    /** Zero-based page the reader was on. */
    val lastPage: Int = 0,
    /** How far down [lastPage] the reader was, from 0 at the top to 1 at the bottom. */
    val lastPageOffset: Float = 0f,
    val addedAt: Long,
    /** Null until the book is first opened. */
    val lastOpenedAt: Long? = null,
)

/** One stretch with the reader on screen. [endAt] is null while it is still open. */
@Entity(tableName = "reading_session")
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookUri: String,
    val startAt: Long,
    val endAt: Long?,
    /** Updated while the reader is open, so a killed app still leaves a usable end. */
    val lastSeenAt: Long = startAt,
)

@Dao
interface LibraryDao {
    /** Most recently opened first, then never-opened books by title. */
    @Query("SELECT * FROM book ORDER BY lastOpenedAt IS NULL, lastOpenedAt DESC, title COLLATE NOCASE")
    fun books(): Flow<List<BookEntity>>

    @Query("SELECT * FROM book WHERE uri = :uri")
    suspend fun book(uri: String): BookEntity?

    @Query("SELECT * FROM book WHERE lastOpenedAt IS NOT NULL ORDER BY lastOpenedAt DESC LIMIT 1")
    suspend fun lastOpened(): BookEntity?

    @Query("SELECT * FROM book WHERE lastOpenedAt IS NOT NULL ORDER BY lastOpenedAt DESC LIMIT 1")
    fun lastOpenedFlow(): Flow<BookEntity?>

    /** Adding a book that is already in the library keeps its progress. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(book: BookEntity)

    @Query("UPDATE book SET lastPage = :page, lastPageOffset = :offset, lastOpenedAt = :at WHERE uri = :uri")
    suspend fun saveProgress(uri: String, page: Int, offset: Float, at: Long)

    @Query("UPDATE book SET title = :title WHERE uri = :uri")
    suspend fun rename(uri: String, title: String)

    @Query("DELETE FROM book WHERE uri = :uri")
    suspend fun remove(uri: String)

    @Insert
    suspend fun insertReadingSession(session: ReadingSessionEntity): Long

    @Query("UPDATE reading_session SET endAt = :endAt WHERE id = :id")
    suspend fun endReadingSession(id: Long, endAt: Long)

    @Query("UPDATE reading_session SET lastSeenAt = :at WHERE id = :id")
    suspend fun touchReadingSession(id: Long, at: Long)

    /** A killed app leaves sessions open. End them where they were last seen, not now. */
    @Query("UPDATE reading_session SET endAt = lastSeenAt WHERE endAt IS NULL")
    suspend fun closeAbandonedReadingSessions()

    /** Sessions that overlap [from, to), including ones still open. */
    @Query("SELECT * FROM reading_session WHERE startAt < :to AND (endAt IS NULL OR endAt > :from)")
    fun readingSessionsOverlapping(from: Long, to: Long): Flow<List<ReadingSessionEntity>>
}

/** Kept apart from stats.db so a stats schema reset never wipes reading progress. */
@Database(entities = [BookEntity::class, ReadingSessionEntity::class], version = 3, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        @Volatile private var instance: LibraryDatabase? = null

        /** Tidies titles saved from raw file names before cleanup existed. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val rows = db.query("SELECT uri, title FROM book").use { c ->
                    generateSequence { if (c.moveToNext()) c.getString(0) to c.getString(1) else null }.toList()
                }
                for ((uri, title) in rows) {
                    val clean = cleanTitle(title)
                    if (clean != title) db.execSQL("UPDATE book SET title = ? WHERE uri = ?", arrayOf(clean, uri))
                }
            }
        }

        /** Early builds shipped version 1 with and without lastSeenAt, so add the column only if it is missing. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val hasColumn = db.query("PRAGMA table_info(reading_session)").use { c ->
                    val name = c.getColumnIndexOrThrow("name")
                    generateSequence { if (c.moveToNext()) c.getString(name) else null }.any { it == "lastSeenAt" }
                }
                if (!hasColumn) {
                    db.execSQL("ALTER TABLE reading_session ADD COLUMN lastSeenAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE reading_session SET lastSeenAt = startAt")
                }
            }
        }

        const val NAME = "library.db"

        fun get(context: Context): LibraryDatabase = instance ?: synchronized(this) {
            instance ?: open(context).also { instance = it }
        }

        /** A fresh connection with every migration. Tests use it to skip the shared instance. */
        internal fun open(context: Context): LibraryDatabase =
            Room.databaseBuilder(context.applicationContext, LibraryDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
