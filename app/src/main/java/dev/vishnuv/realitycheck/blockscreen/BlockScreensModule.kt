package dev.vishnuv.realitycheck.blockscreen

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BlockScreensModule {
    // Outside backup: designs stay on the phone, and a photo can be of anything the user owns
    @Provides
    @Singleton
    fun blockScreens(@ApplicationContext context: Context): BlockScreens =
        BlockScreens(File(context.noBackupFilesDir, "block_screens").apply { mkdirs() })
}
