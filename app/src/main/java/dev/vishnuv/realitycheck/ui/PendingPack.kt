package dev.vishnuv.realitycheck.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.vishnuv.realitycheck.pack.Pack

// A checked pack waiting for the user to confirm, with a small preview of every image it holds: nothing
// in a pack reaches the overlay without having been shown here
class PendingPack(val pack: Pack, val previews: List<ImageBitmap>) {
    companion object {
        fun of(pack: Pack): PendingPack {
            val previews = pack.manifest.images.mapNotNull { name ->
                val bytes = pack.files[name] ?: return@mapNotNull null
                // Headers were checked against the size cap; still sample down for a small preview
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }
            return PendingPack(pack, previews)
        }
    }
}
