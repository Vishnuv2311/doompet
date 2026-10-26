package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.Arc

// Projectiles in flight. Lives in its own window that exists only while a volley plays.
@SuppressLint("ViewConstructor")
class VolleyView(context: Context, private val projectile: Projectile) : View(context) {
    class Shot(val launchMs: Long, val arc: Arc, val count: Int) {
        var landed = false
    }

    val shots = mutableListOf<Shot>()
    var nowMs = 0L
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
        val image = projectile.bitmap
        val halfW = image.width / 2f
        val halfH = image.height / 2f
        for (shot in shots) {
            if (shot.landed || nowMs < shot.launchMs) continue
            val t = ((nowMs - shot.launchMs).toFloat() / FLIGHT_MS).coerceIn(0f, 1f)
            val x = shot.arc.x(t)
            val y = shot.arc.y(t)
            val rotation = if (projectile.pointsAlongPath) shot.arc.angle(t) - projectile.bitmapAngle else SPIN_DEGREES * t
            canvas.save()
            canvas.rotate(rotation, x, y)
            dst.set(x - halfW, y - halfH, x + halfW, y + halfH)
            canvas.drawBitmap(image, null, dst, paint)
            canvas.restore()
        }
    }

    companion object {
        const val FLIGHT_MS = 520L
        const val SPIN_DEGREES = -540f
    }
}
