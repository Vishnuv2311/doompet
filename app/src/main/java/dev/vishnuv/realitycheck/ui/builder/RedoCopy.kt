package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.cloud.SceneJob

// The words on Fix frames. Prices and the free allowance come from the server; nothing here fixes one.

private fun frames(n: Int) = if (n == 1) "$n frame" else "$n frames"
private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

// A clip's id as a title: "first_strike" is "First strike"
fun clipTitle(name: String): String = name.replace('_', ' ').replaceFirstChar { it.uppercase() }

// Told only while the scene's first fix is still free: a sheet scene that hasn't used it, on a server that offers one
fun freeFixNote(job: SceneJob?, freeFixFrames: Int): String? =
    if (job != null && !job.ultra && !job.freeFixUsed && freeFixFrames > 0) str(R.string.redo_copy_your_first_fix_is_free, frames(freeFixFrames)) else null

fun remakeButtonText(s: RedoUiState): String {
    val count = s.selected.size
    val price = s.price
    return when {
        count == 0 -> str(R.string.redo_copy_tap_the_frames_to_fix)
        // The line over the button says the price didn't load
        s.priceFailed -> str(R.string.redo_copy_remake_frames, frames(count))
        price == null -> str(R.string.make_copy_getting_the_price)
        price == 0 -> str(R.string.redo_copy_remake_free, frames(count))
        else -> str(R.string.redo_copy_remake, frames(count), credits(price))
    }
}

fun wholeText(price: Int?): String = if (price == null) str(R.string.redo_copy_remake_the_whole_scene) else str(R.string.redo_copy_remake_the_whole_scene_2, credits(price))
