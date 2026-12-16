package com.example.save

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "match_history")
data class MatchRecordEntity(
    @PrimaryKey val matchId: String,
    val timestamp: Long,
    val homeClub: String,
    val awayClub: String,
    val homeScore: Int,
    val awayScore: Int,
    val competition: String,
    val coinsEarned: Int
)

@Dao
interface MatchHistoryDao {
    @Query("SELECT * FROM match_history ORDER BY timestamp DESC LIMIT 50")
    fun observeRecentMatches(): Flow<List<MatchRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(record: MatchRecordEntity)

    @Query("DELETE FROM match_history")
    suspend fun clearAll()
}

@Database(entities = [MatchRecordEntity::class], version = 1, exportSchema = false)
abstract class MatchHistoryDatabase : RoomDatabase() {
    abstract fun matchHistoryDao(): MatchHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: MatchHistoryDatabase? = null

        fun getInstance(context: Context): MatchHistoryDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MatchHistoryDatabase::class.java,
                    "apex_eleven_records.db"
                ).build().also { INSTANCE = it }
            }
    }
}

class MatchHistoryRepository(private val dao: MatchHistoryDao) {
    val recentMatches: Flow<List<MatchRecordEntity>> = dao.observeRecentMatches()

    suspend fun recordMatch(record: MatchRecordEntity) {
        dao.insertMatch(record)
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}
