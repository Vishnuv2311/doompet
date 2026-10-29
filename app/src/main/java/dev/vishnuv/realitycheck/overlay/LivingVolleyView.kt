package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.living.LivingSim
import kotlin.math.hypot

// The thrower at the volley's screen edge and the thrown things in the air. Lives in its own window, from
// that edge to the widget, that exists only while a volley plays. Screen px; the window's origin is
// (originX, originY).
@SuppressLint("ViewConstructor")
class LivingVolleyView(
    context: Context,
    private val art: LivingArt,
    private val sim: LivingSim,
    private val widgetPx: Float,
    private val throwerPx: Float,
) : View(context) {
    var originX = 0f
    var originY = 0f
    var nowMs = 0L

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        color = Color.argb(115, 255, 220, 90); strokeWidth = widgetPx * 0.07f
    }
    private val core = Paint(glow).apply { color = Color.parseColor("#fff7cf"); strokeWidth = widgetPx * 0.025f }
    private val bolt = Path()
    private val dst = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(-originX, -originY)
        val thrower = art.thrower
        if (thrower != null) sim.throwerPose(nowMs)?.let { draw(canvas, thrower, it.x, it.y, throwerPx, it.rotation, it.alpha, it.flip) }
        for (shot in sim.shots) {
            if (!shot.visible) continue
            if (shot.bolt > 0f) drawBolt(canvas, shot.fromX, shot.fromY, shot.toX, shot.toY, shot.seed, shot.bolt)
            draw(canvas, art.thrown, shot.x, shot.y, shot.sizePx, shot.rotation, shot.alpha, shot.flip)
        }
        canvas.restore()
    }

    // A jagged lightning bolt, the same jags for the whole strike (the lab's drawZap)
    private fun drawBolt(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, seed: Int, alpha: Float) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len = hypot(dx, dy).coerceAtLeast(1f)
        bolt.rewind()
        for (i in 0..BOLT_SEGMENTS) {
            val t = i / BOLT_SEGMENTS.toFloat()
            val j = if (i == 0 || i == BOLT_SEGMENTS) 0f else (jag(seed, i) - 0.5f) * widgetPx * 0.18f
            val x = x0 + dx * t - dy / len * j
            val y = y0 + dy * t + dx / len * j
            if (i == 0) bolt.moveTo(x, y) else bolt.lineTo(x, y)
        }
        glow.alpha = (115 * alpha).toInt()
        core.alpha = (255 * alpha).toInt()
        c.drawPath(bolt, glow)
        c.drawPath(bolt, core)
    }

    private fun draw(c: Canvas, bitmap: Bitmap, x: Float, y: Float, size: Float, degrees: Float, alpha: Float, flip: Boolean) {
        if (size <= 0f || alpha <= 0f) return
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        val k = size / maxOf(bitmap.width, bitmap.height)
        val hw = bitmap.width * k / 2
        val hh = bitmap.height * k / 2
        c.save()
        c.translate(x, y)
        if (degrees != 0f) c.rotate(degrees)
        if (flip) c.scale(-1f, 1f)
        dst.set(-hw, -hh, hw, hh)
        c.drawBitmap(bitmap, null, dst, paint)
        c.restore()
    }

    private companion object {
        const val BOLT_SEGMENTS = 7

        // 0..1 from (seed, i), steady from frame to frame without a Random per frame
        fun jag(seed: Int, i: Int): Float {
            var h = seed * 374761393 + i * 668265263
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
        }
    }
}
