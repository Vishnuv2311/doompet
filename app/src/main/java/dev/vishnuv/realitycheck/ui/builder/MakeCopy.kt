package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.shop.FreeRoute

// What the Make screens say. Prices, frame counts and waits come from the server and are only formatted here.

private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

// A price on a button or line: no credits is the free first scene
internal fun priceText(n: Int) = if (n == 0) str(R.string.make_copy_free) else credits(n)

fun makeButtonText(s: MakeState): String = when {
    s.action == MakeAction.UNAVAILABLE -> str(R.string.make_copy_our_ai_isn_t_in)
    s.action == MakeAction.SIGN_IN -> str(R.string.join_steps_sign_in_with_google)
    s.starting -> "Starting…"
    // Make it mine: the idea is the words, the photo the victim
    s.fromListing != null && !canMakeWithOurAi(s.fromListing) -> str(R.string.make_copy_our_ai_can_t_make)
    s.fromListing != null && s.photo == null -> str(R.string.make_copy_add_a_photo_first)
    // The line under the frames says the price didn't load
    s.priceFailed -> str(R.string.make_copy_make)
    s.price == null -> str(R.string.make_copy_getting_the_price)
    else -> str(R.string.make_copy_make_scene, priceText(s.price))
}

// Make it again starts on the tap only when the composer holds the brief and its price is on the button
fun MakeState.againStarts(): Boolean = !composerEmpty && canMake() && price != null

fun againLabel(s: MakeState): String {
    val price = s.price
    return if (s.againStarts() && price != null) str(R.string.builder_problem_make_again_price, priceText(price)) else str(R.string.builder_problem_make_again)
}

// Null while the balance is unknown
fun balanceText(balance: Int?): String? = balance?.let { str(R.string.make_copy_you_have, credits(it)) }

// Above Make: the free first scene while it's there and nothing was bought, else the balance (null while unknown)
fun footerLine(s: MakeState): String? =
    if (s.freeSceneLeft > 0 && (s.credits ?: 0) == 0) str(R.string.make_copy_first_scene_free, s.freeSceneLeft)
    else balanceText(s.credits)

// The exact frame count, else the next one up, else the largest. Null when the server gave no times.
fun waitRange(waitMinutes: Map<Int, IntRange>, frames: Int): IntRange? =
    waitMinutes[frames]
        ?: waitMinutes.keys.filter { it > frames }.minOrNull()?.let { waitMinutes[it] }
        ?: waitMinutes.keys.maxOrNull()?.let { waitMinutes[it] }

fun waitLine(range: IntRange?): String {
    val leave = str(R.string.make_copy_you_can_leave_it_keeps)
    return if (range == null) leave else str(R.string.make_copy_usually_to_minutes, range.first, range.last, leave)
}

// The waiting screen's line under the words: style, frames and what it cost. Each part is left out when unknown.
fun briefLine(style: KitStyle?, frames: Int, price: Int?): String = listOfNotNull(
    style?.label,
    if (frames == 1) "1 frame" else "$frames frames",
    price?.let(::priceText),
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
