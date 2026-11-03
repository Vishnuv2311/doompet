package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef

// A scene at its end as one still, for the obituary card: the scene's final stage (SceneStill.end) and,
// for a pet, one stuck arrow per reel counted, drawn as the overlay draws them over the dead pose
object DeadStill {
    // A square sizePx ARGB_8888 bitmap with a transparent ground. Any failure gives the dead cat with its
    // arrows, as Scenes.prepare falls back to the cat.
    @WorkerThread
    fun render(context: Context, ref: SceneRef, sizePx: Int, packs: PackStore, framesShown: Int?, count: Int): Bitmap =
        try {
            draw(context, ref, sizePx, packs, framesShown, count)
        } catch (e: Exception) {
            draw(context, SceneChoice.CAT.ref, sizePx, packs, null, count)
        }

    private fun draw(context: Context, ref: SceneRef, sizePx: Int, packs: PackStore, framesShown: Int?, count: Int): Bitmap {
        val end = SceneStill.end(context, ref, packs, sizePx, framesShown)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val dst = RectF()
            val still = end.at(1, 1)
            if (still != null) {
                dst.set(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
                canvas.drawBitmap(still, null, dst, paint)
            }
            // No arrows floating on an empty card
            if (still != null && end.kind == StillKind.PET) {
                // A built-in pet is itself; anything else drawn as a pet is the cat it fell back to
                val choice = (ref as? SceneRef.BuiltIn)?.let(SceneChoice::from)?.takeIf { it.petRes != null } ?: SceneChoice.CAT
                val body = StuckArrowPoints.of(choice)
                if (body != null) {
                    // A pet whose arrow can't be made still shows, without them
                    val arrow = try {
                        Scenes.arrow(context, (sizePx * Scenes.ARROW_LENGTH).toInt())
                    } catch (e: Exception) {
                        null
                    }
                    if (arrow != null) {
                        drawStuckTails(canvas, arrow, body, count, sizePx, sizePx, sizePx, paint, dst, Rect())
                        arrow.recycle()
                    }
                }
            }
            return out
        } catch (e: Exception) {
            out.recycle()
            throw e
        } finally {
            end.stills.forEach { it?.recycle() }
        }
    }
}
