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
)

@Dao
interface StatsDao {
    @Insert
    suspend fun insertEvent(event: StatEventEntity)

    @Insert
    suspend fun insertSession(session: ReelSessionEntity): Long

    @Query("UPDATE reel_session SET endAt = :endAt WHERE endAt IS NULL")
    suspend fun closeOpenSessions(endAt: Long)

    /** After a crash an open session has no real end. Count nothing rather than inflate. */
    @Query("UPDATE reel_session SET endAt = startAt WHERE endAt IS NULL")
    suspend fun voidOpenSessions()

    @Query("SELECT * FROM stat_event WHERE at >= :from AND at < :to")
    fun eventsBetween(from: Long, to: Long): Flow<List<StatEventEntity>>

    /** Sessions that overlap [from, to), including ones still open. */
    @Query("SELECT * FROM reel_session WHERE startAt < :to AND (endAt IS NULL OR endAt > :from)")
    fun sessionsOverlapping(from: Long, to: Long): Flow<List<ReelSessionEntity>>
}

@Database(entities = [StatEventEntity::class, ReelSessionEntity::class], version = 1, exportSchema = false)
abstract class StatsDatabase : RoomDatabase() {
    abstract fun dao(): StatsDao

    companion object {
        @Volatile private var instance: StatsDatabase? = null

        fun get(context: Context): StatsDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, StatsDatabase::class.java, "stats.db")
                .build().also { instance = it }
        }
    }
}
