package dev.vishnuv.realitycheck.ads

import android.content.Context
import android.util.Log
import com.facebook.FacebookSdk
import com.facebook.appevents.AppEventsConstants
import com.facebook.appevents.AppEventsLogger
import dev.vishnuv.realitycheck.BuildConfig

/**
 * Events sent to Meta so Instagram install ads can measure and optimise past the install.
 * Install and app open are logged by the SDK itself. The SDK starts from its own provider and
 * stays off while `facebook_app_id` is blank, so every call here checks it first. A build that reports
 * nothing (debug, or profile with -PnoStats) sends Meta nothing either: the manifest turns the SDK's own
 * events off there, and calls here return early.
 */
object MetaEvents {
    private const val PREFS = "meta_events"
    private const val TRACKING_ON = "tracking_on_logged"

    /**
     * Tracking turned on for the first time on this install: the real activation, sent as Meta's
     * standard "completed tutorial" event so ads can optimise for it. Reads prefs: call off the main thread.
     */
    fun trackingOn(context: Context) {
        if (!BuildConfig.STATS_ON || !FacebookSdk.isInitialized()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(TRACKING_ON, false)) return
        try {
            AppEventsLogger.newLogger(context).logEvent(AppEventsConstants.EVENT_NAME_COMPLETED_TUTORIAL)
            prefs.edit().putBoolean(TRACKING_ON, true).apply()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w("MetaEvents", "tracking-on event not sent", e)
        }
    }
}
