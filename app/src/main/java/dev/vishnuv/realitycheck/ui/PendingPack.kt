package dev.vishnuv.realitycheck.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.previews

// A checked pack waiting for the user to confirm, with a small preview of every image it holds: nothing
// in a pack reaches the overlay without having been shown here. broken: a frame that won't open, so the pack
// can't be installed.
class PendingPack(val pack: Pack, val previews: List<ImageBitmap>, val broken: String?) {
    companion object {
        // Up to 300 of these sit in memory together, so they stay small
        private const val PREVIEW_PX = 96

        fun of(pack: Pack): PendingPack {
            val previews = previews(pack) { bytes ->
                runCatching { SceneArt.decodeBytes(bytes, PREVIEW_PX).asImageBitmap() }.getOrNull()
            }
            return PendingPack(pack, previews.images, previews.broken)
        }
    }
}
