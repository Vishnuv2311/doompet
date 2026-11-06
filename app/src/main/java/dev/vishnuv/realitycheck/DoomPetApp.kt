package dev.vishnuv.realitycheck

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.vishnuv.realitycheck.cloud.AppCheckSetup
import dev.vishnuv.realitycheck.health.DailyCheck
import dev.vishnuv.realitycheck.notes.MorningReport
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.widget.PetWidgets
import dev.vishnuv.realitycheck.stats.Stats

@HiltAndroidApp
class DoomPetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any Firebase call: Our AI's functions only answer the real app
        AppCheckSetup.install()
        Stats.start(this)
        // Config refresh, detector health and the tracking-stopped notice (KEEP: a no-op once scheduled)
        DailyCheck.schedule(this)
        // The pet's notification channels, so they're in Android's settings before the first note; the morning note
        PetNotes.createChannels(this)
        MorningReport.book(this)
        // The widget's midnight redraw (a no-op without a widget)
        PetWidgets.bookMidnight(this)
    }
}
