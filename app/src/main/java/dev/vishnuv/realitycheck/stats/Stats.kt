package dev.vishnuv.realitycheck.stats

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.scene.SceneRef

/**
 * The app's one way into Google Analytics for Firebase and Crashlytics. Debug builds send nothing (the manifest
 * also turns both SDKs' own collection off there), nor does a profile build made with -PnoStats; other profile
 * builds and release builds do. Until [start] runs, as in JVM tests, every call does nothing, so code that logs
 * needs no fakes. Calls are cheap and safe from any thread.
 */
object Stats {
    private const val TAG = "Stats"

    @Volatile private var sink: Sink? = null

    // From Application.onCreate, before anything logs
    fun start(context: Context) {
        if (!BuildConfig.STATS_ON) return
        sink = FirebaseSink(context.applicationContext)
    }

    fun log(event: StatEvent) {
        if (BuildConfig.DEBUG) Log.d(TAG, "${event.name} ${event.params}")
        sink?.run { guarded { log(event) } }
    }

    // A screen view: [name] from screenName or BLOCK_SCREEN. Also kept as a Crashlytics breadcrumb.
    fun screen(name: String, screenClass: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "screen $name")
        sink?.run { guarded { screen(name, screenClass) } }
    }

    /**
     * An error the app caught and carried on from, sent to Crashlytics as a non-fatal. [where] says what failed in
     * our own fixed words. Only [scrub]'s copy is sent: the exception's message never leaves the phone.
     */
    fun error(where: String, e: Throwable) {
        if (BuildConfig.DEBUG) Log.w(TAG, where, e)
        sink?.run { guarded { error(where, scrub(where, e)) } }
    }

    /**
     * What a non-fatal sends: each exception in the chain keeps its class name and stack, and loses its message,
     * which can hold a file path (with a limited app's package name), a pack's scene.json text or a server reply.
     */
    internal fun scrub(where: String, e: Throwable, depth: Int = 0): Throwable {
        val cause = e.cause?.takeIf { it !== e && depth < MAX_CAUSES }?.let { scrub("caused by", it, depth + 1) }
        return Scrubbed("$where: ${e.javaClass.name}", cause).apply { stackTrace = e.stackTrace }
    }

    internal class Scrubbed(message: String, cause: Throwable?) : Exception(message, cause)

    private const val MAX_CAUSES = 8

    // A Crashlytics key, sent with any later crash or non-fatal
    fun key(name: String, value: String) {
        sink?.run { guarded { key(name, value) } }
    }

    /**
     * The scene the overlay over reels plays, set each time the reel service builds it: the Crashlytics key
     * "scene", and the Analytics user property "scene", which GA attaches to every later event, so active users
     * split by scene shows which victim people really use (the default included, which select_scene never sees).
     * The value is a built-in's name, "lab", "market" or only "pack" (sceneKey). A scene installed from the market
     * also sets "market_scene" to its listing's id; any other scene clears it. Each needs a user-scoped custom
     * dimension in GA before reports can show it.
     */
    fun sceneInUse(ref: SceneRef, listingId: String?) {
        val fromMarket = ref is SceneRef.Installed && listingId != null
        val value = StatEvent.sceneKey(ref, fromMarket)
        key(SCENE, value)
        val listing = if (fromMarket) StatEvent.listingId(listingId!!) else null
        sink?.run { guarded { userProperty(SCENE, value); userProperty(MARKET_SCENE, listing) } }
    }

    private const val SCENE = "scene"
    private const val MARKET_SCENE = "market_scene"

    /**
     * The reel service connected: logs TrackingOn the first time on this install. Marked only when it was sent,
     * so a debug build never uses up the first time. Reads prefs: call off the main thread.
     */
    fun trackingOn(context: Context) {
        if (sink == null) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(TRACKING_ON_SENT, false)) return
        prefs.edit().putBoolean(TRACKING_ON_SENT, true).apply()
        log(StatEvent.TrackingOn)
    }

    private const val PREFS = "stats"
    private const val TRACKING_ON_SENT = "tracking_on_sent"

    // Statistics must never be why the app breaks
    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "not sent", e)
        }
    }

    private interface Sink {
        fun log(event: StatEvent)
        fun screen(name: String, screenClass: String)
        fun error(where: String, e: Throwable)
        fun key(name: String, value: String)
        // null clears it
        fun userProperty(name: String, value: String?)
    }

    private class FirebaseSink(context: Context) : Sink {
        private val analytics = FirebaseAnalytics.getInstance(context)
        private val crashlytics = FirebaseCrashlytics.getInstance()

        override fun log(event: StatEvent) {
            // https://firebase.google.com/docs/analytics/events
            analytics.logEvent(event.name, bundleOf(event.params))
            crashlytics.log("event ${event.name}")
        }

        override fun screen(name: String, screenClass: String) {
            // Log a screen view event
            // https://firebase.google.com/docs/analytics/screenviews#kotlin
            analytics.logEvent(
                FirebaseAnalytics.Event.SCREEN_VIEW,
                Bundle().apply {
                    putString(FirebaseAnalytics.Param.SCREEN_NAME, name)
                    putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass)
                },
            )
            crashlytics.log("screen $name")
        }

        // e: already scrubbed
        override fun error(where: String, e: Throwable) {
            // https://firebase.google.com/docs/crashlytics/android/customize-crash-reports#log-excepts
            crashlytics.log(where)
            crashlytics.recordException(e)
        }

        override fun key(name: String, value: String) {
            // https://firebase.google.com/docs/crashlytics/android/customize-crash-reports#add-keys
            crashlytics.setCustomKey(name, value)
        }

        override fun userProperty(name: String, value: String?) {
            // https://firebase.google.com/docs/analytics/user-properties?platform=android
            analytics.setUserProperty(name, value)
        }

        private fun bundleOf(params: Map<String, Any>) = Bundle().apply {
            for ((k, v) in params) when (v) {
                is String -> putString(k, v)
                is Long -> putLong(k, v)
                is Double -> putDouble(k, v)
                else -> throw IllegalArgumentException("Analytics takes strings, longs and doubles, not ${v.javaClass.simpleName} ($k)")
            }
        }
    }
}
