package dev.vishnuv.realitycheck.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import dev.vishnuv.realitycheck.data.model.TrackedApp

@Database(entities = [TrackedApp::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackedAppDao(): TrackedAppDao

    companion object {
        const val DATABASE_NAME = "reality_check_db"
    }
}
