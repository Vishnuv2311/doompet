package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.scene.BUMP_PEAK
import dev.vishnuv.realitycheck.scene.CountRoll
import dev.vishnuv.realitycheck.scene.digitAt

// Today's count under the victim: a capsule with the number, sized from the widget. It only draws what CountRoll
// says, and it moves on the scene's frame clock, so at rest it draws nothing. Each digit sits in a cell as wide
// as the widest digit, so numbers don't jiggle. Drawing allocates nothing.
@SuppressLint("ViewConstructor")
class CountView(context: Context, private val roll: CountRoll, widgetPx: Int) : View(context), ClockRider {
    private val textPx = widgetPx * TEXT_SIZE
    private val capsuleH = textPx * CAPSULE_HEIGHT
    private val sidePad = textPx * SIDE_PADDING
    private val capsule = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = textPx
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.manrope)
        fontVariationSettings = "'wght' 700"
    }
    private val cell = "0123456789".maxOf { text.measureText(it.toString()) }
    private val baseline = -(text.ascent() + text.descent()) / 2
    private val rect = RectF()
    private val digit = CharArray(1)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override val moving get() = roll.rolling

    override fun step(now: Long): Boolean {
        if (!roll.rolling) return false
        roll.advance(now)
        invalidate()
        return roll.rolling
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        // At the window's top, close to the victim, with just enough room for the bump
        val cy = capsuleH * BUMP_PEAK / 2
        val halfW = (roll.digitsWide * cell + 2 * sidePad) / 2
        rect.set(cx - halfW, cy - capsuleH / 2, cx + halfW, cy + capsuleH / 2)
        capsule.color = ColorUtils.blendARGB(UNDER_BACK, OVER_BACK, roll.over)
        text.color = ColorUtils.blendARGB(UNDER_TEXT, OVER_TEXT, roll.over)
        canvas.save()
        canvas.scale(roll.scale, roll.scale, cx, cy)
        canvas.drawRoundRect(rect, capsuleH / 2, capsuleH / 2, capsule)
        canvas.clipRect(rect)
        val right = rect.right - sidePad
        val y = cy + baseline
        var i = 0
        while (true) {
            val old = digitAt(roll.from, i)
            val new = digitAt(roll.shown, i)
            if (old < 0 && new < 0) break
            val x = right - (i + 0.5f) * cell
            if (old == new) {
                drawDigit(canvas, new, x, y)
            } else {
                // The old one slides out at the top, the new one comes in from below
                if (old >= 0) drawDigit(canvas, old, x, y - roll.progress * capsuleH)
                if (new >= 0) drawDigit(canvas, new, x, y + (1 - roll.progress) * capsuleH)
            }
            i++
        }
        canvas.restore()
    }

    private fun drawDigit(canvas: Canvas, value: Int, x: Float, y: Float) {
        digit[0] = '0' + value
        canvas.drawText(digit, 0, 1, x, y, text)
    }

    private companion object {
        // In widget widths and, below it, in text sizes
        const val TEXT_SIZE = 0.16f
        const val CAPSULE_HEIGHT = 1.5f
        const val SIDE_PADDING = 0.6f
        const val UNDER_BACK = 0x99000000.toInt()
        const val UNDER_TEXT = 0xFFFFFFFF.toInt()
        const val OVER_BACK = 0xFFFF6B6B.toInt()
        const val OVER_TEXT = 0xFF1C1C1E.toInt()
    }
}
