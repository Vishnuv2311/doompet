package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.scene.frames.FramePlayer
import dev.vishnuv.realitycheck.scene.frames.Geometry
import dev.vishnuv.realitycheck.scene.frames.stageRect

// The victim's current frame in its stage square, in the target window around the widget. Screen px; the
// window's origin is (originX, originY). It only draws what FramePlayer says.
@SuppressLint("ViewConstructor")
class FrameTargetView(
    context: Context,
    private val scene: FrameScene,
    private val player: FramePlayer,
    geo: Geometry,
    originX: Float,
    originY: Float,
) : View(context) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = stageRect(geo, scene.file.box).let { RectF(it.left - originX, it.top - originY, it.right - originX, it.bottom - originY) }
    private val sidePx = dst.width().toInt()

    // The frame on screen, so the overlay redraws only when it changes
    var drawnFrame = -1
        private set

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
        val frame = player.victimFrame
        scene.art.bitmap(frame, sidePx)?.let { canvas.drawBitmap(it, null, dst, paint) }
        drawnFrame = frame
    }
}
