package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.ui.shop.FreeRoute

// What the Make screens say. Prices, frame counts and waits come from the server and are only formatted here.

private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

fun makeButtonText(s: MakeState): String = when {
    s.action == MakeAction.UNAVAILABLE -> "Our AI isn't in this version yet"
    s.action == MakeAction.SIGN_IN -> "Sign in with Google"
    s.starting -> "Starting…"
    // Make it mine: the idea is the words, the photo the victim
    s.fromListing != null && !canMakeWithOurAi(s.fromListing) -> "Our AI can't make this one"
    s.fromListing != null && s.photo == null -> "Add a photo first"
    s.priceFailed -> "Couldn't get the price"
    s.price == null -> "Getting the price…"
    else -> "Make scene · ${credits(s.price)}"
}

// Null while the balance is unknown
fun balanceText(balance: Int?): String? = balance?.let { "You have ${credits(it)}" }

// The exact frame count, else the next one up, else the largest. Null when the server gave no times.
fun waitRange(waitMinutes: Map<Int, IntRange>, frames: Int): IntRange? =
    waitMinutes[frames]
        ?: waitMinutes.keys.filter { it > frames }.minOrNull()?.let { waitMinutes[it] }
        ?: waitMinutes.keys.maxOrNull()?.let { waitMinutes[it] }

fun waitLine(range: IntRange?): String {
    val leave = "You can leave: it keeps going without you."
    return if (range == null) leave else "Usually ${range.first} to ${range.last} minutes. $leave"
}

// The waiting screen's line under the words: style, frames and what it cost. Each part is left out when unknown.
fun briefLine(style: KitStyle?, frames: Int, price: Int?): String = listOfNotNull(
    style?.label,
    if (frames == 1) "1 frame" else "$frames frames",
    price?.let(::credits),
).joinToString(" · ")

// The most frames, below the current count, whose quoted price the balance covers
fun fewerFramesThatFit(stops: List<Int>, prices: Map<Int, Int>, balance: Int, current: Int): Int? =
    stops.filter { it < current && (prices[it] ?: Int.MAX_VALUE) <= balance }.maxOrNull()

// The ways out of the shop that cost nothing more: fewer frames the balance covers, and Your AI
fun freeRoutes(s: MakeState): List<FreeRoute> {
    val fewer = s.frames?.let { frames ->
        s.credits?.let { balance -> fewerFramesThatFit(s.stops, s.stopPrices, balance, frames) }
    }
    val price = fewer?.let { s.stopPrices[it] }
    return listOfNotNull(if (fewer != null && price != null) FreeRoute.FewerFrames(fewer, price) else null, FreeRoute.YourAi)
}
