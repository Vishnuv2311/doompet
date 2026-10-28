package dev.vishnuv.realitycheck

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.vishnuv.realitycheck.cloud.AppCheckSetup

@HiltAndroidApp
class DoomPetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any Firebase call: Our AI's functions only answer the real app
        AppCheckSetup.install()
    }
}
