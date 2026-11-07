package dev.vishnuv.realitycheck.stats

import dev.vishnuv.realitycheck.ui.Route
import dev.vishnuv.realitycheck.ui.encode

/**
 * The name a route is logged under as a screen view. Only the kind of screen: never a listing id, local id or
 * package name a route carries. A route without its own name here gets its encoding's first part, which is a
 * fixed word (the ids come after the separator).
 */
fun screenName(route: Route): String = when (route) {
    Route.Home -> "home"
    Route.Scenes -> "scenes"
    is Route.SceneDetail -> "scene_detail"
    is Route.Make -> if (route.yourAi) "make_your_ai" else "make_our_ai"
    is Route.Redo -> "redo"
    Route.Settings -> "settings"
    Route.Record -> "record"
    Route.KeepRunning -> "keep_running"
    Route.About -> "about"
    Route.Talk -> "talk"
    is Route.Limits -> "limits"
    is Route.BlockEditor -> "block_editor"
    Route.Market -> "market"
    is Route.MarketScene -> "market_scene"
    Route.Welcome -> "welcome"
    Route.Pick -> "pick"
    is Route.Accessibility -> if (route.firstRun) "onboarding_access" else "access"
    else -> route.encode().substringBefore('|')
}

// The block screen over a limited app (BlockActivity, outside MainActivity's routes)
const val BLOCK_SCREEN = "block_screen"
