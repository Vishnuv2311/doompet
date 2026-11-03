package dev.vishnuv.realitycheck.ui.shop

// What the shop sheet says. Prices and packs never appear here: they come from the server and Play.

// A way to get the scene without buying: fewer frames that the balance covers, or the free Your AI path
sealed interface FreeRoute {
    data class FewerFrames(val frames: Int, val price: Int) : FreeRoute
    data object YourAi : FreeRoute
}

private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

// need is null when Settings opens the shop without a price to meet
fun shopTitle(need: Int?, have: Int?): String = when {
    need == null -> "Buy credits"
    have == null -> "You need ${credits(need)}."
    else -> "You need ${credits(need)}, you have $have."
}

fun shopLine(need: Int?, have: Int?): String {
    if (need != null) return "One-time packs through Google Play. No subscription."
    val free = "Our AI scenes cost credits; making one with your own AI is free."
    return if (have == null) free else "You have ${credits(have)}. $free"
}

// Title and second line of a route row
fun routeText(route: FreeRoute): Pair<String, String> = when (route) {
    is FreeRoute.FewerFrames -> "Make it with ${route.frames} frames" to "${credits(route.price)}, which you have"
    FreeRoute.YourAi -> "Make it free with your own AI" to "ChatGPT, Gemini or any AI that draws"
}

// The sheet closes by itself once the balance covers the price (a purchase arrived). It stays open while the
// balance is unknown and when there is no price.
fun shouldClose(need: Int?, have: Int?): Boolean = need != null && have != null && have >= need
