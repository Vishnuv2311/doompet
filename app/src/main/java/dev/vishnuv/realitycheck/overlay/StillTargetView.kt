package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.decalPoints
import dev.vishnuv.realitycheck.scene.stageFor

// A user scene's target: one stage image plus a capped set of decals. It redraws only when what it
// shows changes, or while a recoil plays; at rest Android keeps its drawing and this view costs nothing.
@SuppressLint("ViewConstructor")
class StillTargetView(context: Context, private val art: SceneArt) : View(context), Target {
    override val view: View get() = this
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var stage = 0
    private var decals: List<Pair<Float, Float>> = emptyList()

    override var recoil = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun show(count: Int, limit: Int) {
        val newStage = stageFor(count, limit, art.stages.size)
        // Decals mark hits on the current stage; the final image already shows the damage
        val newDecals = if (newStage == art.stages.lastIndex) emptyList() else decalPoints(DECAL_SEED, count, art.hitRegion)
        if (newStage == stage && newDecals.size == decals.size) return
        stage = newStage
        decals = newDecals
        invalidate()
    }

    // On the hit's decal while decals still go up, else the middle of the hit region
    override fun hitPoint(count: Int, limit: Int): Pair<Float, Float> {
        val onFinal = stageFor(count, limit, art.stages.size) == art.stages.lastIndex
        val region = art.hitRegion
        val (fx, fy) = decalPoints(DECAL_SEED, count, region).lastOrNull()?.takeIf { !onFinal }
            ?: (((region.left + region.right) / 2) to ((region.top + region.bottom) / 2))
        imageRect(art.stages[stage])
        return (dst.left + fx * dst.width()) to (dst.top + fy * dst.height())
    }

    // The stage image fitted into the view, standing on its bottom edge
    private fun imageRect(image: Bitmap) {
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val w = image.width * scale
        val h = image.height * scale
        val left = (width - w) / 2
        dst.set(left, height - h, left + w, height.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        val image = art.stages[stage]
        imageRect(image)
        val left = dst.left
        val top = dst.top
        val w = dst.width()
        val h = dst.height()
        val scale = w / image.width
        canvas.save()
        canvas.rotate(recoil, width / 2f, height.toFloat())
        canvas.drawBitmap(image, null, dst, paint)
        val decal = art.decal ?: return canvas.restore()
        val size = decal.width * scale
        decals.forEachIndexed { i, (fx, fy) ->
            val x = left + fx * w
            val y = top + fy * h
            canvas.save()
            canvas.rotate((i * 137 % 360).toFloat(), x, y)
            dst.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
            canvas.drawBitmap(decal, null, dst, paint)
            canvas.restore()
        }
        canvas.restore()
    }

    private companion object {
        const val DECAL_SEED = 1
    }
}
