package dev.vishnuv.realitycheck.ui.record

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.WorkerThread
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.vishnuv.realitycheck.overlay.SceneStill
import dev.vishnuv.realitycheck.overlay.SceneStills
import dev.vishnuv.realitycheck.overlay.StillKind
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import kotlin.math.ceil

// The record's day faces: the picked scene's stills, one per stage (overlay/SceneStill.kt draws them), seen
// through a crop window. A not-watching day shows the intact stage, so it asks for count 0.

// A window onto a still, as fractions of it
data class Crop(val left: Float, val top: Float, val right: Float, val bottom: Float)

// The mockup's .c-day img window: the art without the empty margin
val ALIVE_CROP = Crop(0.109f, 0.180f, 0.891f, 0.961f)

// The mockup's img.head window: a dead pet lies low, so only its head and shoulders show
val DEAD_PET_CROP = Crop(0.117f, 0.526f, 0.587f, 0.995f)

fun faceCrop(kind: StillKind, dead: Boolean): Crop = if (kind == StillKind.PET && dead) DEAD_PET_CROP else ALIVE_CROP

// One size for every still, so the narrowest window still lands at about the cell's size
fun faceSizePx(cellPx: Int): Int = ceil(cellPx / (DEAD_PET_CROP.right - DEAD_PET_CROP.left)).toInt()

class DayFaces(private val stills: SceneStills) {
    val kind: StillKind get() = stills.kind

    // Converted once per bitmap; stages that share a frame share the conversion
    private val converted = HashMap<Bitmap, ImageBitmap>()

    fun still(count: Int, limit: Int): ImageBitmap? {
        val bitmap = stills.at(count, limit) ?: return null
        return converted.getOrPut(bitmap) { bitmap.asImageBitmap() }
    }
}

@WorkerThread
fun loadFaces(context: Context, ref: SceneRef, store: PackStore, cellPx: Int, framesShown: Int?): DayFaces =
    DayFaces(SceneStill.render(context, ref, store, faceSizePx(cellPx), framesShown = framesShown))
