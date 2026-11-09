package dev.vishnuv.realitycheck.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import dev.vishnuv.realitycheck.R

// The dial is drawn at 112 dp, at most 288 px a side: 288 × 288 × 4 bytes is about 324 KB, so with the 32 dp pet
// the widget's bitmaps stay well under the binder's 1 MB. Both sizes share the one bitmap (RemoteViews sends it once).
internal const val DIAL_DP = 112
internal const val DIAL_MAX_PX = 288

internal fun dialPx(density: Float): Int = (DIAL_DP * density).toInt().coerceIn(DIAL_DP, DIAL_MAX_PX)

/**
 * One static ring per refresh, shared by both RemoteViews sizes. No animation or timer in the launcher.
 * Its colours are the same in light and dark mode (a see-through grey track, orange, red over the limit): the
 * launcher re-themes the layout when the phone switches mode, but a bitmap keeps the colours it was drawn with.
 */
internal fun healthDial(context: Context, fraction: Float, overLimit: Boolean): Bitmap {
    val size = dialPx(context.resources.displayMetrics.density)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = size * 0.055f
    val inset = stroke / 2 + 2
    val bounds = RectF(inset, inset, size - inset, size - inset)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = context.getColor(R.color.widget_dial_track)
    }
    canvas.drawOval(bounds, paint)
    paint.color = context.getColor(if (overLimit) R.color.widget_dial_over else R.color.widget_fill)
    if (fraction > 0) canvas.drawArc(bounds, -90f, fraction.coerceIn(0f, 1f) * 360f, false, paint)
    return bitmap
}
