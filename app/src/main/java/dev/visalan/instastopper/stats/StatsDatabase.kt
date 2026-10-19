package dev.visalan.instastopper.stats

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "stat_event")
data class StatEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val at: Long,
)

@Entity(tableName = "reel_session")
data class ReelSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startAt: Long,
    val endAt: Long?,
    /** Updated every few seconds while open, so a killed service still leaves a usable end. */
    val lastSeenAt: Long = startAt,
)

@Dao
interface StatsDao {
    @Insert
    suspend fun insertEvent(event: StatEventEntity)

    @Insert
    suspend fun insertSession(session: ReelSessionEntity): Long

    @Query("UPDATE reel_session SET endAt = :endAt WHERE endAt IS NULL")
    suspend fun closeOpenSessions(endAt: Long)

    @Query("UPDATE reel_session SET lastSeenAt = :at WHERE endAt IS NULL")
    suspend fun touchOpenSessions(at: Long)

    /** A killed service leaves sessions open. End them where they were last seen, not now. */
    @Query("UPDATE reel_session SET endAt = lastSeenAt WHERE endAt IS NULL")
    suspend fun closeAbandonedSessions()

    @Query("SELECT * FROM stat_event WHERE at >= :from AND at < :to")
    fun eventsBetween(from: Long, to: Long): Flow<List<StatEventEntity>>

    /** Sessions that overlap [from, to), including ones still open. */
    @Query("SELECT * FROM reel_session WHERE startAt < :to AND (endAt IS NULL OR endAt > :from)")
    fun sessionsOverlapping(from: Long, to: Long): Flow<List<ReelSessionEntity>>
}

@Database(entities = [StatEventEntity::class, ReelSessionEntity::class], version = 2, exportSchema = false)
abstract class StatsDatabase : RoomDatabase() {
    abstract fun dao(): StatsDao

    companion object {
        @Volatile private var instance: StatsDatabase? = null

        fun get(context: Context): StatsDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, StatsDatabase::class.java, "stats.db")
                // v2 added lastSeenAt. Only the v1 test builds reset. Any later version needs a real migration,
                // so a schema change can never wipe Reels history without anyone noticing.
                .fallbackToDestructiveMigrationFrom(1)
                .build().also { instance = it }
        }
    }
}
