package dev.vishnuv.realitycheck.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    @Query("SELECT packageName, count FROM reel_days WHERE day = :day ORDER BY count DESC")
    fun perApp(day: String): Flow<List<AppCount>>

    @Query("SELECT COALESCE(SUM(count), 0) FROM reel_days WHERE day = :day")
    suspend fun totalNow(day: String): Int

    @Query("SELECT * FROM reel_days WHERE day >= :from AND day <= :to")
    fun between(from: String, to: String): Flow<List<ReelDay>>

    @Query("SELECT MIN(day) FROM reel_days")
    fun firstDay(): Flow<String?>
}

// The name is kept from the first release on purpose; the schema started over at version 1.
// Never version 4: builds of the first release left this database there, with other tables.
// A rebuild at 4 would fail Room's identity check on those phones, so they downgrade to the
// current version destructively instead (buildDatabase). After 3 comes 5, with
// fallbackToDestructiveMigrationFrom(dropAllTables = true, 4). SchemaVersionTest fails on a 4.json.
@Database(entities = [ReelDay::class, LimitDay::class, WatchDay::class, AppLimit::class], version = 3)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reelDays(): ReelDayDao

    abstract fun limitDays(): LimitDayDao

    abstract fun watchDays(): WatchDayDao

    abstract fun appLimits(): AppLimitDao

    companion object {
        const val NAME = "reality_check_db"
    }
}

// Room's createSql for both new tables, from schemas/.../2.json with ${TABLE_NAME} filled in.
// MigrationSqlTest fails if they drift apart.
val MIGRATION_1_2_SQL: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `limit_days` (`day` TEXT NOT NULL, `dailyLimit` INTEGER NOT NULL, PRIMARY KEY(`day`))",
    "CREATE TABLE IF NOT EXISTS `watch_days` (`day` TEXT NOT NULL, PRIMARY KEY(`day`))",
)

// v2 adds limit_days and watch_days; reel_days is untouched
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_SQL.forEach(db::execSQL)
    }
}
