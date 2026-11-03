package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.ui.Route

// The back stack at cold start. A returning user sees the Accessibility screen over Home, so back lands on Home.
fun startStack(screen: FirstScreen): List<Route> = when (screen) {
    FirstScreen.HOME -> listOf(Route.Home)
    FirstScreen.WELCOME -> listOf(Route.Welcome)
    FirstScreen.ACCESSIBILITY -> listOf(Route.Home, Route.Accessibility(false))
}

// Once onboarding is done its routes never come back, not even from a stack saved before the flag was set.
// The Accessibility screen pushed from Home or Settings (firstRun false) is not onboarding and stays.
fun guardStack(stack: List<Route>, done: Boolean): List<Route> {
    if (!done) return stack.ifEmpty { listOf(Route.Welcome) }
    val kept = stack.filterNot { it == Route.Welcome || it == Route.Pick || it == Route.Accessibility(true) }
    return if (kept.firstOrNull() == Route.Home) kept else listOf(Route.Home) + kept
}

// A screen asked for from outside (an intent). After onboarding it opens over Home. Before, it goes on top of
// onboarding, so it neither skips it nor ends it, and back returns to where the user was.
fun withRequested(stack: List<Route>, route: Route, done: Boolean): List<Route> = when {
    stack.lastOrNull() == route -> stack
    done -> listOf(Route.Home, route)
    else -> stack + route
}

// Leaving the Accessibility screen, granted or not. The first run ends onboarding, so it lands on Home.
fun exitAccessibility(stack: List<Route>, firstRun: Boolean): List<Route> {
    if (firstRun) return listOf(Route.Home)
    return stack.dropLast(1).ifEmpty { listOf(Route.Home) }
}
