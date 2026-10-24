package dev.vishnuv.realitycheck.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vishnuv.realitycheck.data.local.AppDatabase
import dev.vishnuv.realitycheck.data.local.MIGRATION_1_2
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
}
