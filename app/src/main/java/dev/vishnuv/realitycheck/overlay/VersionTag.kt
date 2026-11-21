package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.vishnuv.realitycheck.BuildConfig

// Tester builds only (BuildConfig.TESTER): "v3.0.2 (9)" in a small dark pill above the pet, so a tester's
// recording shows which build ran. Drawn once; it never animates.
@SuppressLint("ViewConstructor")
class VersionTag(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val label = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TEXT_DP * density
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
    }
    private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }
    private val rect = RectF()

    val widthPx = (text.measureText(label) + 2 * PAD_DP * density).toInt()
    val heightPx = (TEXT_DP * density * 1.6f).toInt()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, height / 2f, height / 2f, back)
        canvas.drawText(label, width / 2f, height / 2f - (text.ascent() + text.descent()) / 2, text)
    }

    private companion object {
        const val TEXT_DP = 10f
        const val PAD_DP = 6f
    }
}
