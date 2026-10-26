package dev.vishnuv.realitycheck.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.data.AppDatabase
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.pack.PackStore
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            // Builds of the first release left this database at version 4; the rewrite starts over at 1
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()

    @Provides
    fun reelDays(db: AppDatabase): ReelDayDao = db.reelDays()

    // Outside backup: packs can hold photos of people and things the user owns
    @Provides
    @Singleton
    fun packs(@ApplicationContext context: Context): PackStore =
        PackStore(File(context.noBackupFilesDir, "packs").apply { mkdirs() })
}
