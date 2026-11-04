package dev.vishnuv.realitycheck.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.data.AppDatabase
import dev.vishnuv.realitycheck.data.AppLimitDao
import dev.vishnuv.realitycheck.data.LimitDayDao
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.WatchDayDao
import dev.vishnuv.realitycheck.data.buildDatabase
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.pack.PackStore
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase = buildDatabase(context)

    @Provides
    fun reelDays(db: AppDatabase): ReelDayDao = db.reelDays()

    @Provides
    fun limitDays(db: AppDatabase): LimitDayDao = db.limitDays()

    @Provides
    fun appLimits(db: AppDatabase): AppLimitDao = db.appLimits()

    @Provides
    fun watchDays(db: AppDatabase): WatchDayDao = db.watchDays()

    // Outside backup: packs can hold photos of people and things the user owns
    @Provides
    @Singleton
    fun packs(@ApplicationContext context: Context): PackStore =
        PackStore(File(context.noBackupFilesDir, "packs").apply { mkdirs() })

    // The market's record of which scenes came from where, shared by everything that needs it
    @Provides
    @Singleton
    fun marketLinks(market: Market): MarketLinks = market.links
}
