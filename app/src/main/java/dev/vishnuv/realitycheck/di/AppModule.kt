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
import com.google.firebase.messaging.FirebaseMessaging
import dev.vishnuv.realitycheck.cloud.FeedbackFunctions
import dev.vishnuv.realitycheck.feedback.FeedbackBox
import dev.vishnuv.realitycheck.feedback.FeedbackStore
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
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

    // Talk to DoomPet's one chat. Outside backup: a thread's secret must not travel to another phone. The token is
    // asked for while FeedbackBox holds its lock, so a phone with no Play services gives up after 5 s.
    @Provides
    @Singleton
    fun feedbackBox(@ApplicationContext context: Context, api: FeedbackFunctions): FeedbackBox {
        val random = SecureRandom()
        return FeedbackBox(
            store = FeedbackStore(File(File(context.noBackupFilesDir, "feedback").apply { mkdirs() }, "chat.json")),
            api = api,
            ids = { ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) } },
            now = System::currentTimeMillis,
            token = { withTimeoutOrNull(5_000) { FirebaseMessaging.getInstance().token.await() } },
        )
    }
}
