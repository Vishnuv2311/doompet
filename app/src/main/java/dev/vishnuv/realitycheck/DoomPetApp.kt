package dev.vishnuv.realitycheck

import android.app.Application
import android.content.Context
import dev.vishnuv.realitycheck.util.Strings
import android.os.StrictMode
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.HiltAndroidApp
import dev.vishnuv.realitycheck.cloud.AppCheckSetup
import dev.vishnuv.realitycheck.health.DailyCheck
import dev.vishnuv.realitycheck.notes.MorningReport
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.notes.ReplyNotes
import dev.vishnuv.realitycheck.widget.PetWidgets
import dev.vishnuv.realitycheck.stats.Stats

@HiltAndroidApp
class DoomPetApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Before anything can ask for a string: content providers start ahead of onCreate
        Strings.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Debug builds log disk and network work on the main thread, and leaked closables, sockets and receivers
        // (the reel service shares this process for hours). Logged, never fatal: other apps' code runs here too.
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build())
        }
        // Before any Firebase call: Our AI's functions only answer the real app
        AppCheckSetup.install()
        Stats.start(this)
        limitStorageRetries()
        // Config refresh, detector health and the tracking-stopped notice (KEEP: a no-op once scheduled)
        DailyCheck.schedule(this)
        // The pet's notification channels, so they're in Android's settings before the first note; the morning note
        PetNotes.createChannels(this)
        ReplyNotes.createChannel(this)
        MorningReport.book(this)
        // The widget's midnight redraw (a no-op without a widget)
        PetWidgets.bookMidnight(this)
    }

    // Storage's own retries run for minutes by default, so offline a market tile, Use it, a photo upload or a market
    // send would spin instead of failing to the app's offline line. Setting them is a few fields on the instance
    // (no network, no disk). A phone where Storage can't start keeps the defaults; its calls fail where they're made.
    private fun limitStorageRetries() {
        try {
            FirebaseStorage.getInstance().apply {
                setMaxDownloadRetryTimeMillis(STORAGE_DOWNLOAD_RETRY_MS)
                setMaxOperationRetryTimeMillis(STORAGE_OPERATION_RETRY_MS)
                setMaxUploadRetryTimeMillis(STORAGE_UPLOAD_RETRY_MS)
            }
        } catch (e: RuntimeException) {
            Stats.error("storage retry limits not set", e)
        }
    }

    private companion object {
        const val STORAGE_DOWNLOAD_RETRY_MS = 15_000L
        const val STORAGE_OPERATION_RETRY_MS = 15_000L
        const val STORAGE_UPLOAD_RETRY_MS = 60_000L
    }
}
