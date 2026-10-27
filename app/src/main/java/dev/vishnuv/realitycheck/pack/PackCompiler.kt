package dev.vishnuv.realitycheck.pack

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.annotation.WorkerThread
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID

// What the user picked in the scene builder
data class PackDraft(
    val name: String,
    // Intact first, final last
    val stages: List<Uri>,
    // A stage's extra frame for blinks, by stage index
    val alts: Map<Int, Uri> = emptyMap(),
    // CREATURE, OBJECT or STILL
    val life: String = "OBJECT",
    val projectile: Uri,
    val decal: Uri?,
    // left, top, right, bottom as fractions of a stage image
    val hitRegion: List<Float>,
    val projectileAlongPath: Boolean,
    // Which way the projectile art points, in degrees (0 = right, -90 = up); only for ALONG_PATH
    val projectileAngle: Float = -90f,
)

// Turns picked images into a pack: each is decoded at a bounded size, scaled and re-encoded as WebP
// (which also drops any metadata in the original). The result goes through the same PackReader checks
// as a pack shared by someone else before it is installed.
class PackCompiler(private val resolver: ContentResolver, private val store: PackStore) {
    @WorkerThread
    fun compile(draft: PackDraft): InstalledPack {
        val files = LinkedHashMap<String, ByteArray>()
        val stageNames = draft.stages.mapIndexed { i, uri ->
            "stage_$i.webp".also { files[it] = webp(uri, STAGE_PX) }
        }
        val alts = draft.alts.filterKeys { it in stageNames.indices }.map { (i, uri) ->
            stageNames[i] to "stage_${i}_alt.webp".also { files[it] = webp(uri, STAGE_PX) }
        }.toMap()
        files[PROJECTILE] = webp(draft.projectile, SPRITE_PX)
        draft.decal?.let { files[DECAL] = webp(it, SPRITE_PX) }
        val manifest = PackManifest(
            id = UUID.randomUUID().toString(),
            name = draft.name.trim().take(40),
            stages = stageNames,
            projectile = ProjectileSpec(
                image = PROJECTILE,
                motion = if (draft.projectileAlongPath) ProjectileSpec.ALONG_PATH else ProjectileSpec.SPIN,
                angle = if (draft.projectileAlongPath) draft.projectileAngle else 0f,
            ),
            decal = draft.decal?.let { DECAL },
            hitRegion = draft.hitRegion,
            life = draft.life,
            alts = alts,
        )
        val bytes = ByteArrayOutputStream().also { PackWriter.write(manifest, files, it) }.toByteArray()
        return when (val read = PackReader.read(ByteArrayInputStream(bytes))) {
            is PackRead.Ok -> store.install(read.pack)
            is PackRead.Rejected -> error("Scene couldn't be built: ${read.reason}")
        }
    }

    private fun webp(uri: Uri, maxPx: Int): ByteArray {
        val bitmap = decode(uri, maxPx)
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        bitmap.compress(format, QUALITY, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    // Never decodes the full-size original: the decoder downsamples to fit maxPx
    private fun decode(uri: Uri, maxPx: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Applies the photo's EXIF rotation
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val scale = minOf(1f, maxPx.toFloat() / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        // API 26-27: no EXIF rotation; such photos may come in sideways
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Couldn't read that image")
        val scale = maxPx.toFloat() / maxOf(decoded.width, decoded.height)
        if (scale >= 1f) return decoded
        return Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
    }

    private companion object {
        const val STAGE_PX = 512
        const val SPRITE_PX = 256
        const val QUALITY = 90
        const val PROJECTILE = "projectile.webp"
        const val DECAL = "decal.webp"
    }
}
