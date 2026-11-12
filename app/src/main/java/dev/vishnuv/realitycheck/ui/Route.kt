package dev.vishnuv.realitycheck.ui

import dev.vishnuv.realitycheck.scene.SceneRef
import java.net.URLDecoder
import java.net.URLEncoder

// Where the user is in the app. Each route is a string so a listSaver can keep the back stack
// through rotation and process death.
sealed interface Route {
    data object Home : Route
    data object Scenes : Route

    // remaking: the installed scene being made again; fromListing: the market listing a "Make it mine" copy starts from.
    // pickPhoto: open the photo picker on arrival. It is never encoded, so a restored stack doesn't ask again.
    data class Make(
        val remaking: String? = null,
        val yourAi: Boolean = false,
        val fromListing: String? = null,
        val pickPhoto: Boolean = false,
    ) : Route
    data class Redo(val localId: String) : Route

    // Making a scene on a computer with the Scene Kit, from the Your AI tab
    data object SceneKit : Route
    data object Settings : Route
    data object Record : Route

    // The maker's page, and the feedback chat (both from Settings)
    data object About : Route
    data object Talk : Route

    // The steps that stop this phone's maker from stopping DoomPet (Settings, setup and the tracking notice)
    data object KeepRunning : Route

    // open: the app whose limit opens once the list is there (the block screen's "Change the limit");
    // askAccess: the editor just saved a limit for it, so ask for what it still needs, as the sheet's Save does
    data class Limits(val open: String? = null, val askAccess: Boolean = false) : Route
    data class SceneDetail(val ref: SceneRef) : Route

    // The block screen editor for one limited app. limitToSave: the sheet's new limit, saved with the design;
    // shared: editing the design shared by all limited apps (the switch starts on)
    data class BlockEditor(val packageName: String, val limitToSave: Int?, val shared: Boolean) : Route

    // The market list, and one listing's page
    data object Market : Route
    data class MarketScene(val listingId: String) : Route

    // Onboarding: Welcome, then Pick, then Accessibility. firstRun: the onboarding step (no back arrow, leaving
    // ends onboarding); otherwise the disclosure pushed from Home or Settings before turning the service on.
    // stopped: from the "Android stopped it" notice, where the service is still listed as on, so the screen stays
    // instead of leaving as one whose grant is already given.
    data object Welcome : Route
    data object Pick : Route
    data class Accessibility(val firstRun: Boolean, val stopped: Boolean = false) : Route

    companion object
}

/**
 * The back stack once the block screen editor for [packageName] finishes (saved, discarded or closed): the
 * editor goes, and the app's limit sheet reopens with the new preview. A Limits just below becomes
 * `Limits(open = packageName)`, so there is never a second Limits; anything else gets one pushed. [askAccess]:
 * the editor saved a limit, so the Limits screen asks for any access the limit still needs.
 */
fun leaveBlockEditor(stack: List<Route>, packageName: String, askAccess: Boolean): List<Route> {
    val below = if (stack.lastOrNull() is Route.BlockEditor) stack.dropLast(1) else stack
    val sheet = Route.Limits(open = packageName, askAccess = askAccess)
    return if (below.lastOrNull() is Route.Limits) below.dropLast(1) + sheet else below + sheet
}

/** The back stack once a scene picked from the builder's Import is added: Make and the Scene Kit guide go. */
fun leaveBuilder(stack: List<Route>): List<Route> =
    stack.dropLastWhile { it is Route.Make || it == Route.SceneKit }.ifEmpty { listOf(Route.Home) }

private const val SEP = '|'

// Ids are percent-encoded, so they can hold the separator. A missing remaking is empty; a present
// one starts with '=', so an empty id and no id stay apart. fromListing is the same as a fourth part.
fun Route.encode(): String = when (this) {
    Route.Home -> "home"
    Route.Scenes -> "scenes"
    Route.Settings -> "settings"
    Route.Record -> "record"
    Route.About -> "about"
    Route.Talk -> "talk"
    Route.KeepRunning -> "keeprunning"
    Route.Market -> "market"
    is Route.MarketScene -> "mscene$SEP${escape(listingId)}"
    is Route.Limits -> listOf("limits", if (open == null) "" else "=" + escape(open), if (askAccess) "1" else "0")
        .joinToString(SEP.toString())
    is Route.SceneDetail -> "scene$SEP${escape(ref.encode())}"
    is Route.Make -> listOf(
        "make",
        if (remaking == null) "" else "=" + escape(remaking),
        if (yourAi) "1" else "0",
        if (fromListing == null) "" else "=" + escape(fromListing),
    ).joinToString(SEP.toString())
    is Route.Redo -> "redo$SEP${escape(localId)}"
    Route.SceneKit -> "scenekit"
    is Route.BlockEditor -> listOf("blockeditor", escape(packageName), limitToSave?.toString() ?: "", if (shared) "1" else "0")
        .joinToString(SEP.toString())
    Route.Welcome -> "welcome"
    Route.Pick -> "pick"
    is Route.Accessibility -> "accessibility$SEP${if (firstRun) "1" else if (stopped) "2" else "0"}"
}

// Anything unknown or malformed is Home
@Suppress("UnusedReceiverParameter")
fun Route.Companion.decode(s: String): Route {
    val parts = s.split(SEP)
    return try {
        when (parts[0]) {
            "home" -> Route.Home
            "scenes" -> if (parts.size == 1) Route.Scenes else Route.Home
            "settings" -> if (parts.size == 1) Route.Settings else Route.Home
            "record" -> if (parts.size == 1) Route.Record else Route.Home
            "about" -> if (parts.size == 1) Route.About else Route.Home
            "talk" -> if (parts.size == 1) Route.Talk else Route.Home
            "keeprunning" -> if (parts.size == 1) Route.KeepRunning else Route.Home
            // Two parts: a stack saved before askAccess
            "limits" -> {
                if (parts.size !in 2..3 || (parts.size == 3 && parts[2] !in listOf("0", "1"))) return Route.Home
                val ask = parts.size == 3 && parts[2] == "1"
                when {
                    parts[1].isEmpty() -> Route.Limits(askAccess = ask)
                    parts[1].startsWith("=") -> Route.Limits(unescape(parts[1].substring(1)), ask)
                    else -> Route.Home
                }
            }
            "scene" -> if (parts.size == 2) Route.SceneDetail(SceneRef.decode(unescape(parts[1]))) else Route.Home
            // Three parts: a stack saved before fromListing
            "make" -> {
                if (parts.size !in 3..4 || parts[2] !in listOf("0", "1")) return Route.Home
                val remaking = when {
                    parts[1].isEmpty() -> null
                    parts[1].startsWith("=") -> unescape(parts[1].substring(1))
                    else -> return Route.Home
                }
                val fromListing = when {
                    parts.size == 3 || parts[3].isEmpty() -> null
                    parts[3].startsWith("=") -> unescape(parts[3].substring(1))
                    else -> return Route.Home
                }
                Route.Make(remaking, parts[2] == "1", fromListing)
            }
            "scenekit" -> if (parts.size == 1) Route.SceneKit else Route.Home
            "redo" -> if (parts.size == 2) Route.Redo(unescape(parts[1])) else Route.Home
            "blockeditor" -> {
                if (parts.size != 4 || parts[1].isEmpty() || parts[3] !in listOf("0", "1")) return Route.Home
                val limit = if (parts[2].isEmpty()) null else parts[2].toIntOrNull()?.takeIf { it > 0 } ?: return Route.Home
                Route.BlockEditor(unescape(parts[1]), limit, parts[3] == "1")
            }
            "market" -> if (parts.size == 1) Route.Market else Route.Home
            "mscene" -> if (parts.size == 2 && parts[1].isNotEmpty()) Route.MarketScene(unescape(parts[1])) else Route.Home
            "welcome" -> if (parts.size == 1) Route.Welcome else Route.Home
            "pick" -> if (parts.size == 1) Route.Pick else Route.Home
            "accessibility" -> when {
                parts.size != 2 -> Route.Home
                parts[1] == "1" -> Route.Accessibility(true)
                parts[1] == "0" -> Route.Accessibility(false)
                parts[1] == "2" -> Route.Accessibility(false, stopped = true)
                else -> Route.Home
            }
            else -> Route.Home
        }
    } catch (_: IllegalArgumentException) {
        Route.Home
    }
}

private fun escape(s: String): String = URLEncoder.encode(s, "UTF-8")

private fun unescape(s: String): String = URLDecoder.decode(s, "UTF-8")
