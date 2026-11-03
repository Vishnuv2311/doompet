package dev.vishnuv.realitycheck.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

// An app's daily time limit, in minutes. No row means no limit.
@Entity(tableName = "app_limits")
data class AppLimit(@PrimaryKey val packageName: String, val minutes: Int)

@Dao
interface AppLimitDao {
    @Query("SELECT * FROM app_limits")
    fun all(): Flow<List<AppLimit>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(limit: AppLimit)

    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun remove(packageName: String)
}

// Room's createSql for app_limits, from schemas/.../3.json with ${TABLE_NAME} filled in.
// SchemaVersionTest fails if they drift apart.
val MIGRATION_2_3_SQL: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `app_limits` (`packageName` TEXT NOT NULL, `minutes` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
)

// v3 adds app_limits; reel_days, limit_days and watch_days are untouched
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3_SQL.forEach(db::execSQL)
    }
}
