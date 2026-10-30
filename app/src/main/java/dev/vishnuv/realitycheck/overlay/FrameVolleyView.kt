package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.frames.ActorPose
import dev.vishnuv.realitycheck.scene.frames.FramePlayer

// The thrower at the volley's screen edge and the thrown things in the air, as FramePlayer places them. Lives
// in its own window, from that edge to the widget, that exists only while a volley plays. Screen px; the
// window's origin is (originX, originY).
@SuppressLint("ViewConstructor")
class FrameVolleyView(
    context: Context,
    private val scene: FrameScene,
    private val player: FramePlayer,
) : View(context) {
    var originX = 0f
    var originY = 0f

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
        canvas.translate(-originX, -originY)
        draw(canvas, player.thrower)
        for (shot in player.shots) draw(canvas, shot)
    }

    private fun draw(c: Canvas, pose: ActorPose) {
        if (!pose.visible || pose.size < 1f) return
        val bitmap = scene.art.bitmap(pose.frame, pose.size.toInt()) ?: return
        val half = pose.size / 2
        c.save()
        c.translate(pose.x, pose.y)
        if (pose.rotation != 0f) c.rotate(pose.rotation)
        if (pose.flip) c.scale(-1f, 1f)
        dst.set(-half, -half, half, half)
        c.drawBitmap(bitmap, null, dst, paint)
        c.restore()
    }
}
