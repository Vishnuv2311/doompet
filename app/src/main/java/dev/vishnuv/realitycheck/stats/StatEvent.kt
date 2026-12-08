package dev.vishnuv.realitycheck.stats

import dev.vishnuv.realitycheck.scene.SceneRef

/**
 * Every event the app logs to Google Analytics for Firebase beyond what the SDK logs by itself. The privacy page
 * ("Crash reports and statistics") lists them: nothing here may carry a reel count, what was watched, a package
 * name, a caption, the user's words or photo, a pack's local id or an account id. Names and values follow GA's
 * limits (StatEventTest). Never log one per reel: every event here is a user's choice or a once-only moment.
 */
sealed class StatEvent(val name: String, val params: Map<String, Any> = emptyMap()) {

    // Onboarding ended (GA's recommended event)
    data object OnboardingDone : StatEvent("tutorial_complete")

    // The reel service connected for the first time on this install: the activation
    data object TrackingOn : StatEvent("tracking_on")

    // A scene became the picked one; listingId: the market listing it was installed from, if any
    class ScenePicked(ref: SceneRef, from: SceneSource, listingId: String? = null) :
        StatEvent("select_scene", sceneParams(ref, listingId) + ("source" to from.value))

    // Our AI took a job (charged); remake: a whole scene made again; fromListing: Make it mine; free: the account's
    // free first scene, at no credits
    class SceneJobStarted(frames: Int, ultra: Boolean, photo: Boolean, fromListing: Boolean, remake: Boolean, free: Boolean) : StatEvent(
        "scene_job_start",
        mapOf(
            "frames" to frames.toLong(),
            "ultra" to yesNo(ultra),
            "photo" to yesNo(photo),
            "from_listing" to yesNo(fromListing),
            "remake" to yesNo(remake),
            "free" to yesNo(free),
        ),
    )

    // The credit shop opened, and from where
    class ShopOpened(from: ShopSource) : StatEvent("shop_open", mapOf("source" to from.value))

    // A pack was tapped and Play's payment sheet asked for; a finished purchase is Play's own in_app_purchase
    class BuyStarted(productId: String) : StatEvent("buy_start", mapOf("pack" to productId.take(100)))

    // Our AI paid to remake some frames of a scene
    class RedoStarted(frames: Int) : StatEvent("scene_redo_start", mapOf("frames" to frames.toLong()))

    // A new or fixed revision of an Our AI scene was put on the phone
    data object SceneReady : StatEvent("scene_ready")

    // A message was sent from Talk to DoomPet; nothing about it goes with the event
    data object FeedbackSent : StatEvent("feedback_sent")

    // A Your AI scene was saved
    class YourAiSaved(frames: Int) : StatEvent("scene_built", mapOf("method" to "your_ai", "frames" to frames.toLong()))

    // The share sheet was opened for a scene pack or the obituary card (GA's recommended event)
    class Shared(what: Shareable) : StatEvent("share", mapOf("content_type" to what.value))

    // Google sign-in finished (GA's recommended event)
    data object SignedIn : StatEvent("login", mapOf("method" to "google"))

    // An App Limit was saved; only its minutes, never the app
    class AppLimitSet(minutes: Int) : StatEvent("app_limit_set", mapOf("minutes" to minutes.toLong()))

    // Once per reel app per finished day (health/DetectHealth): whether its detector worked, so a reel app update
    // that breaks counting shows up as a jump for that app version. app: our short name (instagram, youtube,
    // snapchat, facebook, tiktok, douyin, tiktok_lite, instagram_lite, facebook_lite, youtube_kids, revanced); app_version: the reel app's version name; result: counted, viewer_only or not_found. No counts.
    class DetectCheck(app: String, appVersion: String, result: String) : StatEvent(
        "detect_check",
        mapOf("app" to app, "app_version" to appVersion.take(36), "result" to result),
    )

    // Setup's Accessibility step sent the user to Android's settings (the step most people leave at)
    data object AccessSettingsOpened : StatEvent("access_settings_open")

    // The pet reached today's limit; at most once a day, with no count
    data object LimitReached : StatEvent("limit_reached")

    // The daily check found tracking off (or never connected today) after it had been on; at most once a day
    class TrackingLost(enabled: Boolean) : StatEvent("tracking_lost", mapOf("still_enabled" to yesNo(enabled)))

    // The home screen widget was added (from the app's offer or the launcher's list)
    data object WidgetAdded : StatEvent("widget_added")

    // Home's cards: the widget offer after a good day, the notification ask after the first hits. answer: yes or no
    class HomeCardAnswered(card: String, yes: Boolean) : StatEvent("home_card", mapOf("card" to card, "answer" to yesNo(yes)))

    // Android's notification permission was answered after Home's ask
    class NotesAllowed(allowed: Boolean) : StatEvent("notes_permission", mapOf("allowed" to yesNo(allowed)))

    // The app asked to be updated: required (below config/app's floor) or nudge (Play has an update)
    class UpdateAsked(required: Boolean) : StatEvent("update_asked", mapOf("kind" to if (required) "required" else "nudge"))

    companion object {
        private fun yesNo(b: Boolean) = if (b) "yes" else "no"

        // A built-in or test scene's name is ours, and so is a market listing's id (public, reviewed, never the
        // user's own); any other installed pack is only "pack" (its name is the user's). listing: the listing an
        // installed pack came from, ignored for any other scene.
        fun sceneParams(ref: SceneRef, listing: String? = null): Map<String, String> = when (ref) {
            is SceneRef.BuiltIn -> mapOf("scene_kind" to "builtin", "scene" to ref.name.lowercase())
            is SceneRef.Lab -> mapOf("scene_kind" to "lab", "scene" to ref.id)
            is SceneRef.Installed ->
                if (listing == null) mapOf("scene_kind" to "pack") else mapOf("scene_kind" to "market", "listing" to listingId(listing))
        }

        // The scene as a Crashlytics key and the Analytics user property "scene": the same, in one value
        fun sceneKey(ref: SceneRef, fromMarket: Boolean = false): String = when (ref) {
            is SceneRef.BuiltIn -> ref.name.lowercase()
            is SceneRef.Lab -> "lab"
            is SceneRef.Installed -> if (fromMarket) "market" else "pack"
        }

        // A listing id as GA takes it (a user property value holds at most 36 characters; ours are UUIDs, 36)
        fun listingId(id: String) = id.take(36)
    }
}

// Where a scene was picked from
enum class SceneSource(val value: String) {
    LIST("list"),
    ONBOARDING("onboarding"),
    MADE("made"),
    MARKET("market"),
    IMPORT("import"),
}

// Where the credit shop was opened: Make, Fix frames, or Settings' account row
enum class ShopSource(val value: String) {
    MAKE("make"),
    FIX("fix"),
    SETTINGS("settings"),
}

enum class Shareable(val value: String) {
    SCENE("scene"),
    OBITUARY("obituary"),
}
