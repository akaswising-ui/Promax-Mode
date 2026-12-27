package com.promax.mode.data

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
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val packageName: String,
    val mode: String,
    val dndEnabled: Boolean,
    val brightness: Float,
    val updatedAt: Long
)

@Entity(tableName = "game_sessions")
data class GameSessionEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val durationMs: Long,
    val mode: String,
    val usedTools: String
)

@Dao
interface GameSpaceDao {
    @Query("SELECT * FROM game_profiles ORDER BY packageName")
    fun observeProfiles(): Flow<List<GameProfileEntity>>

    @Query("SELECT * FROM game_profiles WHERE packageName = :packageName LIMIT 1")
    suspend fun findProfile(packageName: String): GameProfileEntity?

    @Upsert
    suspend fun upsertProfile(profile: GameProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: GameSessionEntity)

    @Query("SELECT * FROM game_sessions WHERE id = :id LIMIT 1")
    suspend fun findSession(id: String): GameSessionEntity?

    @Query(
        "UPDATE game_sessions SET endedAt = :endedAt, durationMs = :durationMs, usedTools = :usedTools " +
            "WHERE id = :id"
    )
    suspend fun completeSession(
        id: String,
        endedAt: Long,
        durationMs: Long,
        usedTools: String
    )

    @Query("SELECT * FROM game_sessions ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<GameSessionEntity>>

    @Query("DELETE FROM game_sessions WHERE startedAt < :cutoff")
    suspend fun deleteSessionsBefore(cutoff: Long)
}

@Database(
    entities = [GameProfileEntity::class, GameSessionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class GameSpaceDatabase : RoomDatabase() {
    abstract fun gameSpaceDao(): GameSpaceDao

    companion object {
        @Volatile
        private var instance: GameSpaceDatabase? = null

        fun getInstance(context: Context): GameSpaceDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GameSpaceDatabase::class.java,
                    "game-space.db"
                ).build().also { instance = it }
            }
        }
    }
}
