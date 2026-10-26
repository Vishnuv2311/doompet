package dev.vishnuv.realitycheck.overlay

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.scene.Region

// A user scene's target art, decoded once at about the size it is drawn. Stages go from intact to final.
class SceneArt(
    val stages: List<Bitmap>,
    val decal: Bitmap,
    // Where projectiles land and decals go, as fractions of a stage image
    val hitRegion: Region,
) {
    companion object {
        // The hand-made starter scene: stones thrown at a car
        fun car(res: Resources, targetPx: Int) = SceneArt(
            stages = listOf(
                decode(res, R.drawable.scene_car_intact, targetPx),
                decode(res, R.drawable.scene_car_final, targetPx),
            ),
            decal = decode(res, R.drawable.scene_crack, targetPx / 4),
            hitRegion = Region(0.1f, 0.47f, 0.88f, 0.76f),
        )

        // Downsample while decoding (no full-size bitmap is ever held), then scale to the exact size
        fun decode(res: Resources, @DrawableRes id: Int, maxPx: Int): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, id, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            val decoded = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inSampleSize = sample })
            val scale = maxPx.toFloat() / maxOf(decoded.width, decoded.height)
            if (scale >= 1f) return decoded
            return Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
                .also { if (it !== decoded) decoded.recycle() }
        }
    }
}
