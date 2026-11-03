package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.SceneJob

// The words on Fix frames. Prices and the free allowance come from the server; nothing here fixes one.

private fun frames(n: Int) = if (n == 1) "$n frame" else "$n frames"
private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

// A clip's id as a title: "first_strike" is "First strike"
fun clipTitle(name: String): String = name.replace('_', ' ').replaceFirstChar { it.uppercase() }

// Told only while the scene's first fix is still free: a sheet scene that hasn't used it, on a server that offers one
fun freeFixNote(job: SceneJob?, freeFixFrames: Int): String? =
    if (job != null && !job.ultra && !job.freeFixUsed && freeFixFrames > 0) "Your first fix is free for up to ${frames(freeFixFrames)}" else null

fun remakeButtonText(s: RedoUiState): String {
    val count = s.selected.size
    val price = s.price
    return when {
        count == 0 -> "Tap the frames to fix"
        s.priceFailed -> "Couldn't get the price"
        price == null -> "Getting the price…"
        price == 0 -> "Remake ${frames(count)} · Free"
        else -> "Remake ${frames(count)} · ${credits(price)}"
    }
}

fun wholeText(price: Int?): String = if (price == null) "Remake the whole scene" else "Remake the whole scene · ${credits(price)}"
