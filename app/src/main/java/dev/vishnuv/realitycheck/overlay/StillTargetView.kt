package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import dev.vishnuv.realitycheck.scene.LifePreset
import dev.vishnuv.realitycheck.scene.Reaction
import dev.vishnuv.realitycheck.scene.decalPoints
import dev.vishnuv.realitycheck.scene.landOn
import dev.vishnuv.realitycheck.scene.stageFor

// A user scene's target: one stage image (or its extra frame during a blink) plus a capped set of marks.
// A new stage cross-fades in with a shake and a dust puff; the final stage collapses into place.
@SuppressLint("ViewConstructor")
class StillTargetView(context: Context, private val art: SceneArt, puff: Bitmap) : MotionTargetView(context, puff) {
    override val life: LifePreset get() = art.life
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var count = 0
    private var limit = 1
    private var stage = 0
    private var previousStage = -1
    private var stageAt = 0L
    private var decals: List<Pair<Float, Float>> = emptyList()
    private var popAt = Long.MIN_VALUE / 2

    override val health: Float get() = (count.toFloat() / limit).coerceIn(0f, 1f)
    override val final: Boolean get() = stage == art.stages.lastIndex
    override val hasAlt: Boolean get() = art.alts.getOrNull(stage) != null

    override fun show(count: Int, limit: Int, animate: Boolean) {
        this.count = count
        this.limit = limit
        val newStage = stageFor(count, limit, art.stages.size)
        // Marks show hits on the current stage; the final image already shows the damage
        val newDecals = if (newStage == art.stages.lastIndex) emptyList()
        else decalPoints(DECAL_SEED, count, art.hitRegion).map { land(art.stages[newStage], it) }
        val changed = newStage != stage || newDecals.size != decals.size
        if (newStage != stage) {
            if (animate) {
                val now = now()
                previousStage = stage
                stageAt = now
                motion.react(if (newStage == art.stages.lastIndex) Reaction.COLLAPSE else Reaction.STAGE_CHANGE, now)
                imageRect(art.stages[newStage])
                puff(dst.centerX(), dst.centerY(), dst.width() * 0.9f, now)
            } else previousStage = -1
            stage = newStage
        }
        if (changed) {
            decals = newDecals
            invalidate()
        }
    }

    override fun impact(now: Long) {
        super.impact(now)
        if (decals.isNotEmpty()) popAt = now
        else hitPoint(count, limit).let { (x, y) -> puff(x, y, width * 0.35f, now) }
    }

    override fun animating(now: Long) = now - stageAt < CROSSFADE_MS || now - popAt < POP_MS

    // On the hit's mark while marks still go up, else the middle of the hit region, dropped onto the art of
    // the stage the hit brings
    override fun hitPoint(count: Int, limit: Int): Pair<Float, Float> {
        val hitStage = stageFor(count, limit, art.stages.size)
        val image = art.stages[hitStage]
        val onFinal = hitStage == art.stages.lastIndex
        val region = art.hitRegion
        val (fx, fy) = land(image, decalPoints(DECAL_SEED, count, region).lastOrNull()?.takeIf { !onFinal }
            ?: (((region.left + region.right) / 2) to ((region.top + region.bottom) / 2)))
        imageRect(image)
        return (dst.left + fx * dst.width()) to (dst.top + fy * dst.height())
    }

    private fun land(image: Bitmap, point: Pair<Float, Float>) = landOn(point.first, point.second, image.width, image.height) { x, fromY ->
        IntArray(image.height - fromY).also { image.getPixels(it, 0, 1, x, fromY, 1, it.size) }
    }

    // The stage image fitted into the view, standing on its bottom edge
    private fun imageRect(image: Bitmap) {
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val w = image.width * scale
        val h = image.height * scale
        val left = (width - w) / 2
        dst.set(left, height - h, left + w, height.toFloat())
    }

    override fun drawTarget(canvas: Canvas, alt: Boolean) {
        val fade = ((nowMs - stageAt).toFloat() / CROSSFADE_MS).coerceIn(0f, 1f)
        if (previousStage >= 0 && fade < 1f) {
            drawImage(canvas, art.stages[previousStage], 1f - fade)
            drawImage(canvas, art.stages[stage], fade)
        } else {
            val image = (if (alt) art.alts.getOrNull(stage) else null) ?: art.stages[stage]
            drawImage(canvas, image, 1f)
        }
        drawDecals(canvas)
    }

    private fun drawImage(canvas: Canvas, image: Bitmap, alpha: Float) {
        imageRect(image)
        paint.alpha = (255 * alpha).toInt()
        canvas.drawBitmap(image, null, dst, paint)
        paint.alpha = 255
    }

    private fun drawDecals(canvas: Canvas) {
        val decal = art.decal ?: return
        imageRect(art.stages[stage])
        val left = dst.left
        val top = dst.top
        val w = dst.width()
        val h = dst.height()
        // A fixed share of the image, whatever size the mark art came in, so marks never bury the target
        val base = w * DECAL_SIZE
        val pop = ((nowMs - popAt).toFloat() / POP_MS).coerceIn(0f, 1f)
        decals.forEachIndexed { i, (fx, fy) ->
            // The newest mark pops in larger and settles
            val size = if (i == decals.lastIndex && pop < 1f) base * (1f + 0.8f * (1f - pop)) else base
            val x = left + fx * w
            val y = top + fy * h
            canvas.save()
            canvas.rotate((i * 137 % 360).toFloat(), x, y)
            dst.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
            canvas.drawBitmap(decal, null, dst, paint)
            canvas.restore()
        }
    }

    private companion object {
        const val DECAL_SEED = 1
        const val CROSSFADE_MS = 260L
        const val POP_MS = 260L
        const val DECAL_SIZE = 0.16f
    }
}
