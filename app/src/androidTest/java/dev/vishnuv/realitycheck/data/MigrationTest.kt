package dev.vishnuv.realitycheck.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vishnuv.realitycheck.data.local.AppDatabase
import dev.vishnuv.realitycheck.data.local.MIGRATION_1_2
import dev.vishnuv.realitycheck.data.local.MIGRATION_2_3
import dev.vishnuv.realitycheck.data.local.MIGRATION_3_4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun migrate1To2KeepsTrackedApps() {
        helper.createDatabase("migration-test", 1).use { db ->
            db.execSQL("INSERT INTO tracked_apps (packageName, limitMinutes, motivationalText, imageUri, isTrackingEnabled) VALUES ('com.example', 30, 'hi', NULL, 1)")
        }
        val db = helper.runMigrationsAndValidate("migration-test", 2, true, MIGRATION_1_2)
        db.query("SELECT packageName FROM tracked_apps").use {
            it.moveToFirst()
            assertEquals("com.example", it.getString(0))
        }
        db.query("SELECT COUNT(*) FROM reel_day_counts").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate2To3KeepsTodaysHealth() {
        helper.createDatabase("migration-test-3", 2).use { db ->
            db.execSQL("INSERT INTO reel_day_counts (day, packageName, count) VALUES (1000, 'com.google.android.youtube', 12)")
        }
        val db = helper.runMigrationsAndValidate("migration-test-3", 3, true, MIGRATION_2_3)
        // Reels counted before damage existed were one hit each, so the pet's health doesn't jump
        db.query("SELECT count, damage FROM reel_day_counts").use {
            it.moveToFirst()
            assertEquals(12, it.getInt(0))
            assertEquals(12, it.getInt(1))
        }
    }

    @Test
    fun migrate3To4KeepsReelHistory() {
        helper.createDatabase("migration-test-4", 3).use { db ->
            db.execSQL("INSERT INTO reel_day_counts (day, packageName, count, damage) VALUES (1000, 'com.instagram.android', 7, 9)")
        }
        val db = helper.runMigrationsAndValidate("migration-test-4", 4, true, MIGRATION_3_4)
        db.query("SELECT count, damage FROM reel_day_counts").use {
            it.moveToFirst()
            assertEquals(7, it.getInt(0))
            assertEquals(9, it.getInt(1))
        }
        db.query("SELECT COUNT(*) FROM app_usage_days").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }
}
