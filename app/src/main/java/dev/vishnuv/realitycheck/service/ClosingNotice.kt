package dev.vishnuv.realitycheck.service

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import dev.vishnuv.realitycheck.R

/**
 * "{app} closes in 1 minute", drawn like a toast in the service's own overlay window. A Toast from an app that
 * isn't in front is dropped while its notifications are off ("Suppressing toast ... by user request"), and
 * DoomPet only asks for notifications in Our AI, so most phones would never see the warning. Bottom centre, not
 * touchable, gone after [SHOW_MS]; TalkBack reads it as a pane appearing. Main thread only.
 */
internal class ClosingNotice(private val context: Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var shown: View? = null
    private val hide = Runnable { dismiss() }

    fun show(text: String) {
        dismiss()
        val dp = context.resources.displayMetrics.density
        val view = TextView(context).apply {
            this.text = text
            setTextColor(TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = runCatching { ResourcesCompat.getFont(context, R.font.manrope) }.getOrNull()
            gravity = Gravity.CENTER
            maxWidth = (MAX_WIDTH_DP * dp).toInt()
            setPadding((20 * dp).toInt(), (12 * dp).toInt(), (20 * dp).toInt(), (12 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 24 * dp
                setColor(FILL)
            }
        }
        ViewCompat.setAccessibilityPaneTitle(view, text)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (BOTTOM_DP * dp).toInt()
            windowAnimations = android.R.style.Animation_Toast
        }
        try {
            windows.addView(view, params)
        } catch (e: RuntimeException) {
            return // no window to draw in (the service is going): nothing to warn over
        }
        shown = view
        main.postDelayed(hide, SHOW_MS)
    }

    fun dismiss() {
        main.removeCallbacks(hide)
        val view = shown ?: return
        shown = null
        try {
            windows.removeViewImmediate(view)
        } catch (e: RuntimeException) {
            // already gone with its window
        }
    }

    private companion object {
        /** A long toast's time on screen. */
        const val SHOW_MS = 3_500L
        const val BOTTOM_DP = 72
        const val MAX_WIDTH_DP = 320
        const val FILL = 0xF0303033.toInt()
        const val TEXT = 0xFFFFFFFF.toInt()
    }
}
