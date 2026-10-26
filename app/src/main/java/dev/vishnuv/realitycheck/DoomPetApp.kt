package dev.vishnuv.realitycheck

import android.app.Application
import com.airbnb.lottie.LottieCompositionFactory
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DoomPetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // A cached pet keeps its decoded art (about 9 MB) for as long as the foreground service keeps the
        // process alive; trying pets in the picker would pile them up. Only the chosen pet and the arrow stay.
        LottieCompositionFactory.setMaxCacheSize(2)
    }
}
