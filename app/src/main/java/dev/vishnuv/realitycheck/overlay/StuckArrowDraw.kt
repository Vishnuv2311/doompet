package dev.vishnuv.realitycheck.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import dev.vishnuv.realitycheck.scene.StuckBody
import dev.vishnuv.realitycheck.scene.stuckArrows

// A dead pet's stuck arrows, one per reel counted today, drawn over its pose. The overlay draws them every
// frame, so the caller passes its own scratch paint and rects and nothing new is made here.
// Only the tail sticks out: the arrow's lower part, its cut edge on the body point, turned so the
// buried head points the way the arrow flew
internal fun drawStuckTails(
    canvas: Canvas, arrow: Bitmap, body: StuckBody, count: Int, width: Int, height: Int, sizePx: Int,
    paint: Paint, dst: RectF, tailSrc: Rect,
) {
    val scale = STUCK_SCALE * width / sizePx
    val tailW = arrow.width * scale
    val tailH = arrow.height * (1 - BURIED) * scale
    tailSrc.set(0, (arrow.height * BURIED).toInt(), arrow.width, arrow.height)
    for (stuck in stuckArrows(body, count)) {
        val x = stuck.x * width
        val y = stuck.y * height
        canvas.save()
        canvas.rotate(stuck.angle + 90f, x, y)
        dst.set(x - tailW / 2, y, x + tailW / 2, y + tailH)
        canvas.drawBitmap(arrow, tailSrc, dst, paint)
        canvas.restore()
    }
}

// Stuck arrows are drawn smaller than flying ones, with the front part buried
private const val STUCK_SCALE = 0.45f
private const val BURIED = 0.4f
