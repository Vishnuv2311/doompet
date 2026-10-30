package dev.vishnuv.realitycheck.overlay

import android.content.res.AssetManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.LifePreset
import dev.vishnuv.realitycheck.scene.Region
import java.io.File

// A user scene's target art, decoded once at about the size it is drawn. Stages go from intact to final.
class SceneArt(
    val stages: List<Bitmap>,
    // Marks left where shots land; a pack may have none
    val decal: Bitmap?,
    // Where projectiles land and decals go, as fractions of a stage image
    val hitRegion: Region,
    val life: LifePreset = LifePreset.OBJECT,
    // Each stage's extra frame for blinks, or null
    val alts: List<Bitmap?> = stages.map { null },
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

        // An installed pack's images, checked when the pack was read
        fun pack(store: PackStore, pack: InstalledPack, targetPx: Int): SceneArt {
            fun image(name: String, px: Int) = decodeFile(store.file(pack.localId, name) ?: error("Missing $name"), px)
            val m = pack.manifest
            return SceneArt(
                stages = m.stages.map { image(it, targetPx) },
                decal = m.decal?.let { image(it, targetPx / 4) },
                hitRegion = Region(m.hitRegion[0], m.hitRegion[1], m.hitRegion[2], m.hitRegion[3]),
                life = runCatching { LifePreset.valueOf(m.life) }.getOrDefault(LifePreset.OBJECT),
                alts = m.stages.map { stage -> m.alts[stage]?.let { image(it, targetPx) } },
            )
        }

        fun decodeFile(file: File, maxPx: Int): Bitmap = decodeScaled(maxPx) { BitmapFactory.decodeFile(file.path, it) }

        fun decode(res: Resources, @DrawableRes id: Int, maxPx: Int): Bitmap =
            decodeScaled(maxPx) { BitmapFactory.decodeResource(res, id, it) }

        fun decodeBytes(bytes: ByteArray, maxPx: Int): Bitmap =
            decodeScaled(maxPx) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }

        fun decodeAsset(assets: AssetManager, path: String, maxPx: Int): Bitmap =
            decodeScaled(maxPx) { options -> assets.open(path).use { BitmapFactory.decodeStream(it, null, options) } }

        // Downsample while decoding (no full-size bitmap is ever held), then scale to the exact size
        private fun decodeScaled(maxPx: Int, decode: (BitmapFactory.Options) -> Bitmap?): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decode(bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            val decoded = decode(BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("Undecodable image")
            val scale = maxPx.toFloat() / maxOf(decoded.width, decoded.height)
            if (scale >= 1f) return decoded
            return Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
                .also { if (it !== decoded) decoded.recycle() }
        }
    }
}
