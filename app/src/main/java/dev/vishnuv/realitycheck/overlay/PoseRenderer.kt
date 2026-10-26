package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.Base64
import androidx.annotation.RawRes
import androidx.annotation.WorkerThread
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable

// Renders poses of a built-in pet's Lottie into small bitmaps. The Lottie embeds a large atlas (about
// 6 MB decoded), so it is loaded only to render a new pose or play the death sequence, then dropped;
// what stays in memory is a display-sized bitmap per pose.
class PoseRenderer(private val context: Context, @RawRes private val res: Int) {
    @WorkerThread
    fun load(): LottieDrawable {
        // No cache key: the composition must not outlive this drawable
        val composition = LottieCompositionFactory.fromRawResSync(context, res, null).value
            ?: error("Pet animation $res failed to load")
        // A drawable outside a View has no image loader, so the embedded atlas is decoded here
        for (asset in composition.images.values) {
            if (asset.bitmap != null) continue
            val data = asset.fileName.substringAfter("base64,", "").ifEmpty { continue }
            val bytes = Base64.decode(data, Base64.DEFAULT)
            asset.bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        return LottieDrawable().apply { setComposition(composition) }
    }

    @WorkerThread
    fun render(markers: Collection<String>, sizePx: Int): Map<String, Bitmap> {
        val drawable = load()
        return markers.associateWith { drawable.renderMarker(it, sizePx) }
    }
}

// A marker's middle frame: poses breathe a little over their span, the middle is the settled pose
fun LottieDrawable.renderMarker(marker: String, sizePx: Int): Bitmap {
    val span = composition.getMarker(marker) ?: error("No marker $marker")
    frame = (span.startFrame + span.durationFrames / 2).toInt()
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    // Lottie scales the composition to its bounds
    setBounds(0, 0, sizePx, sizePx)
    draw(Canvas(bitmap))
    return bitmap
}
