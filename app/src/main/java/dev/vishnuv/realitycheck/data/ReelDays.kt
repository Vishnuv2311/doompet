package dev.vishnuv.realitycheck.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// Reels counted per local day (ISO date) and app
@Entity(tableName = "reel_days", primaryKeys = ["day", "packageName"])
data class ReelDay(val day: String, val packageName: String, val count: Int)

// One app's share of a day, as the obituary lists it
data class AppCount(val packageName: String, val count: Int)

@Dao
interface ReelDayDao {
    // Not an upsert: ON CONFLICT ... DO UPDATE needs SQLite 3.24 (API 30), minSdk is 26
    @Transaction
    suspend fun increment(day: String, packageName: String) {
        insertZero(day, packageName)
        bump(day, packageName)
    }

    @Query("INSERT OR IGNORE INTO reel_days (day, packageName, count) VALUES (:day, :packageName, 0)")
    suspend fun insertZero(day: String, packageName: String)

    @Query("UPDATE reel_days SET count = count + 1 WHERE day = :day AND packageName = :packageName")
    suspend fun bump(day: String, packageName: String)

    @Query("SELECT COALESCE(SUM(count), 0) FROM reel_days WHERE day = :day")
    fun total(day: String): Flow<Int>

    @Query("SELECT packageName, count FROM reel_days WHERE day = :day ORDER BY count DESC")
    fun perApp(day: String): Flow<List<AppCount>>

    @Query("SELECT COALESCE(SUM(count), 0) FROM reel_days WHERE day = :day")
    suspend fun totalNow(day: String): Int
}

// The name is kept from the first release on purpose; the schema starts over at version 1
@Database(entities = [ReelDay::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reelDays(): ReelDayDao

    companion object {
        const val NAME = "reality_check_db"
    }
}
