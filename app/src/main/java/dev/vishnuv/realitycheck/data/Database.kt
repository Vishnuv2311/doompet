package dev.vishnuv.realitycheck.data

import android.content.Context
import androidx.room.Room

// The one way the database is opened, by the app and by MigrationTest
fun buildDatabase(context: Context, name: String = AppDatabase.NAME): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        // Builds of the first release left this database at version 4; the rewrite starts over at 1
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
