package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.Moment
import dev.vishnuv.realitycheck.scene.Reaction
import dev.vishnuv.realitycheck.scene.TargetMotion
import dev.vishnuv.realitycheck.scene.Transform

// Shared by every target: bracing, reactions and life moments move the drawing about its base, and
// dust puffs pop where something happens. Redraws only from step(), which SceneOverlay calls on frames
// it is already drawing; at rest nothing here runs.
abstract class MotionTargetView(context: Context, private val puff: Bitmap) : View(context), Target {
    override val view: View get() = this
    protected val motion = TargetMotion()
    protected var transform = Transform()
        private set
    protected var nowMs = 0L
        private set
    private val puffs = ArrayList<Puff>(4)
    private val puffPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val puffDst = RectF()

    private class Puff(val x: Float, val y: Float, val size: Float, val at: Long)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    protected val energy: Float get() = 1f - 0.6f * health

    override fun incoming(on: Boolean, now: Long) = motion.brace(on, now)

    override fun impact(now: Long) = motion.react(Reaction.IMPACT, now)

    override fun startMoment(moment: Moment, now: Long) = motion.play(moment, energy, now)

    // Subclasses: true while their own effects (cross-fades, pops) still play
    protected open fun animating(now: Long): Boolean = false

    override fun step(now: Long): Boolean {
        nowMs = now
        val next = motion.transform(now)
        val hadPuffs = puffs.isNotEmpty()
        puffs.removeAll { now - it.at > PUFF_MS }
        // Redraw only when something on this view changed: while a shot is in flight the target is
        // usually still, and only the volley window needs frames
        if (next != transform || hadPuffs || animating(now)) {
            transform = next
            invalidate()
        }
        return motion.moving(now) || puffs.isNotEmpty() || animating(now)
    }

    override fun reacting(now: Long) = motion.reacting(now) || puffs.isNotEmpty() || animating(now)

    // A dust puff centred on (x, y), size in pixels
    protected fun puff(x: Float, y: Float, size: Float, now: Long) {
        if (puffs.size == 4) puffs.removeAt(0)
        puffs += Puff(x, y, size, now)
    }

    protected fun now() = System.nanoTime() / 1_000_000

    // Draws the target's content with alt telling whether to show the stage's extra frame
    protected abstract fun drawTarget(canvas: Canvas, alt: Boolean)

    // Drawn on top, outside the motion (marks stay put)
    protected open fun drawOverlay(canvas: Canvas) {}

    final override fun onDraw(canvas: Canvas) {
        val t = transform
        val pivotX = width / 2f
        val pivotY = height.toFloat()
        canvas.save()
        canvas.translate(t.dx * width, t.dy * height)
        canvas.rotate(t.rotation, pivotX, pivotY)
        canvas.scale(t.scaleX, t.scaleY, pivotX, pivotY)
        drawTarget(canvas, t.alt)
        canvas.restore()
        drawOverlay(canvas)
        for (p in puffs) {
            val progress = ((nowMs - p.at).toFloat() / PUFF_MS).coerceIn(0f, 1f)
            val size = p.size * (0.6f + 0.6f * progress)
            puffPaint.alpha = (255 * (1f - progress)).toInt()
            puffDst.set(p.x - size / 2, p.y - size / 2, p.x + size / 2, p.y + size / 2)
            canvas.drawBitmap(puff, null, puffDst, puffPaint)
        }
    }

    private companion object {
        const val PUFF_MS = 420L
    }
}
