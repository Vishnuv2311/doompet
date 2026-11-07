package dev.vishnuv.realitycheck

import android.app.Application
import android.content.Context
import dev.vishnuv.realitycheck.util.Strings
import android.os.StrictMode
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
        // Config refresh, detector health and the tracking-stopped notice (KEEP: a no-op once scheduled)
        DailyCheck.schedule(this)
        // The pet's notification channels, so they're in Android's settings before the first note; the morning note
        PetNotes.createChannels(this)
        ReplyNotes.createChannel(this)
        MorningReport.book(this)
        // The widget's midnight redraw (a no-op without a widget)
        PetWidgets.bookMidnight(this)
    }
}
