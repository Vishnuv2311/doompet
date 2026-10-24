package dev.vishnuv.realitycheck.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCount
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCountDao

@Database(entities = [TrackedApp::class, ReelDayCount::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackedAppDao(): TrackedAppDao
    abstract fun reelDayCountDao(): ReelDayCountDao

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
