package dev.vishnuv.realitycheck.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.vishnuv.realitycheck.data.model.AppUsageDay
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCount
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCountDao

@Database(entities = [TrackedApp::class, ReelDayCount::class, AppUsageDay::class], version = 4, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackedAppDao(): TrackedAppDao
    abstract fun reelDayCountDao(): ReelDayCountDao
    abstract fun appUsageDayDao(): AppUsageDayDao

    companion object {
        const val DATABASE_NAME = "reality_check_db"
    }
}

// v2 adds per-day reel counts for Doom Scroll
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `reel_day_counts` (`day` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `count` INTEGER NOT NULL, PRIMARY KEY(`day`, `packageName`))")
    }
}

// v3 adds pace-weighted damage. Existing days keep the health they had: every reel counted so far was one hit.
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reel_day_counts` ADD COLUMN `damage` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `reel_day_counts` SET `damage` = `count`")
    }
}

// v4 keeps daily foreground time per app for the Stats screen
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `app_usage_days` (`day` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `foregroundMillis` INTEGER NOT NULL, PRIMARY KEY(`day`, `packageName`))")
    }
}
