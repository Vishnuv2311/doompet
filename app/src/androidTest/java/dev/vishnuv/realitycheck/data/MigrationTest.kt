package dev.vishnuv.realitycheck.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Run on an emulator, never the shared Pixel 8
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun migrate2To3KeepsReelsAndLimitHistory() {
        helper.createDatabase("m23", 2).use {
            it.execSQL("INSERT INTO reel_days (day, packageName, count) VALUES ('2026-11-03', 'com.instagram.android', 18)")
            it.execSQL("INSERT INTO limit_days (day, dailyLimit) VALUES ('0000-01-01', 30)")
        }
        val db = helper.runMigrationsAndValidate("m23", 3, true, MIGRATION_2_3)
        db.query("SELECT count FROM reel_days").use { it.moveToFirst(); assertEquals(18, it.getInt(0)) }
        db.query("SELECT dailyLimit FROM limit_days").use { it.moveToFirst(); assertEquals(30, it.getInt(0)) }
        db.execSQL("INSERT INTO app_limits (packageName, minutes) VALUES ('com.android.chrome', 45)")
        db.query("SELECT minutes FROM app_limits").use { it.moveToFirst(); assertEquals(45, it.getInt(0)) }
    }

    // A phone still on the rebuild's first database (49606dd) goes straight to 3
    @Test fun migrate1To3() {
        helper.createDatabase("m13", 1).use {
            it.execSQL("INSERT INTO reel_days (day, packageName, count) VALUES ('2026-11-03', 'com.instagram.android', 18)")
        }
        val db = helper.runMigrationsAndValidate("m13", 3, true, MIGRATION_1_2, MIGRATION_2_3)
        db.query("SELECT count FROM reel_days").use { it.moveToFirst(); assertEquals(18, it.getInt(0)) }
    }

    // A first-release phone: version 4 with the old tables. Opening it must start over, not crash.
    @Test fun firstReleaseDatabaseStartsOver() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "first-release"
        ctx.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null).use { old ->
            // The createSql of each table, from
            // `git show feature/doom-scroll:app/schemas/dev.vishnuv.realitycheck.data.local.AppDatabase/4.json`
            old.execSQL("CREATE TABLE IF NOT EXISTS `tracked_apps` (`packageName` TEXT NOT NULL, `limitMinutes` INTEGER NOT NULL, `motivationalText` TEXT NOT NULL, `imageUri` TEXT, `isTrackingEnabled` INTEGER NOT NULL, PRIMARY KEY(`packageName`))")
            old.execSQL("CREATE TABLE IF NOT EXISTS `reel_day_counts` (`day` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `count` INTEGER NOT NULL, `damage` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`day`, `packageName`))")
            old.execSQL("CREATE TABLE IF NOT EXISTS `app_usage_days` (`day` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `foregroundMillis` INTEGER NOT NULL, PRIMARY KEY(`day`, `packageName`))")
            old.execSQL("INSERT INTO tracked_apps VALUES ('com.android.chrome', 30, 'hi', NULL, 1)")
            old.version = 4
        }
        val db = buildDatabase(ctx, name)
        runBlocking {
            assertEquals(0, db.reelDays().totalNow("2026-11-03"))
            assertEquals(emptyList<AppLimit>(), db.appLimits().all().first())
        }
        db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE name = 'tracked_apps'").use { assertEquals(0, it.count) }
        db.close()
        ctx.deleteDatabase(name)
    }
}
