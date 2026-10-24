package dev.vishnuv.realitycheck.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.data.local.AppDatabase
import dev.vishnuv.realitycheck.data.local.MIGRATION_1_2
import dev.vishnuv.realitycheck.data.local.TrackedAppDao
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCountDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        ).addMigrations(MIGRATION_1_2).build()
    }

    @Provides
    fun provideTrackedAppDao(database: AppDatabase): TrackedAppDao {
        return database.trackedAppDao()
    }

    @Provides
    fun provideReelDayCountDao(database: AppDatabase): ReelDayCountDao {
        return database.reelDayCountDao()
    }

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("doom_scroll_settings") }
    }
}
