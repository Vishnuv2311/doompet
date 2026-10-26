package dev.vishnuv.realitycheck.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.vishnuv.realitycheck.pack.Pack

// A checked pack waiting for the user to confirm, with small previews of its first and final stage
class PendingPack(val pack: Pack, val previews: List<ImageBitmap>) {
    companion object {
        fun of(pack: Pack): PendingPack {
            val stages = pack.manifest.stages
            val previews = listOf(stages.first(), stages.last()).mapNotNull { name ->
                val bytes = pack.files[name] ?: return@mapNotNull null
                // Headers were checked against the size cap; still sample down for a small preview
                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }
            return PendingPack(pack, previews)
        }
    }
}
