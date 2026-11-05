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

    // A scene became the picked one
    class ScenePicked(ref: SceneRef, from: SceneSource) : StatEvent("select_scene", sceneParams(ref) + ("source" to from.value))

    // Our AI took a job (charged); remake: a whole scene made again; fromListing: Make it mine
    class SceneJobStarted(frames: Int, ultra: Boolean, photo: Boolean, fromListing: Boolean, remake: Boolean) : StatEvent(
        "scene_job_start",
        mapOf(
            "frames" to frames.toLong(),
            "ultra" to yesNo(ultra),
            "photo" to yesNo(photo),
            "from_listing" to yesNo(fromListing),
            "remake" to yesNo(remake),
        ),
    )

    // Our AI paid to remake some frames of a scene
    class RedoStarted(frames: Int) : StatEvent("scene_redo_start", mapOf("frames" to frames.toLong()))

    // A new or fixed revision of an Our AI scene was put on the phone
    data object SceneReady : StatEvent("scene_ready")

    // A Your AI scene was saved
    class YourAiSaved(frames: Int) : StatEvent("scene_built", mapOf("method" to "your_ai", "frames" to frames.toLong()))

    // The share sheet was opened for a scene pack or the obituary card (GA's recommended event)
    class Shared(what: Shareable) : StatEvent("share", mapOf("content_type" to what.value))

    // Google sign-in finished (GA's recommended event)
    data object SignedIn : StatEvent("login", mapOf("method" to "google"))

    // An App Limit was saved; only its minutes, never the app
    class AppLimitSet(minutes: Int) : StatEvent("app_limit_set", mapOf("minutes" to minutes.toLong()))

    companion object {
        private fun yesNo(b: Boolean) = if (b) "yes" else "no"

        // A built-in or test scene's name is ours; an installed pack is only "pack" (its name is the user's)
        fun sceneParams(ref: SceneRef): Map<String, String> = when (ref) {
            is SceneRef.BuiltIn -> mapOf("scene_kind" to "builtin", "scene" to ref.name.lowercase())
            is SceneRef.Lab -> mapOf("scene_kind" to "lab", "scene" to ref.id)
            is SceneRef.Installed -> mapOf("scene_kind" to "pack")
        }

        // The scene as a Crashlytics key: the same, in one value
        fun sceneKey(ref: SceneRef): String = when (ref) {
            is SceneRef.BuiltIn -> ref.name.lowercase()
            is SceneRef.Lab -> "lab"
            is SceneRef.Installed -> "pack"
        }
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

enum class Shareable(val value: String) {
    SCENE("scene"),
    OBITUARY("obituary"),
}
