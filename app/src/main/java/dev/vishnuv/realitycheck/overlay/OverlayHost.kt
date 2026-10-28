package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

// Where SceneOverlay puts its views: overlay windows over the reel app, or a plain layout in the builder's
// preview. Positions are pixels from the host's top left; a width of MATCH_PARENT spans the host.
interface OverlayHost {
    val width: Int
    val height: Int

    fun add(view: View, x: Int, y: Int, width: Int, height: Int)

    fun remove(view: View)
}

// Accessibility overlay windows: not focusable, not touchable
class WindowHost(private val context: Context) : OverlayHost {
    private val windows = context.getSystemService(WindowManager::class.java)

    override val width get() = context.resources.displayMetrics.widthPixels
    override val height get() = context.resources.displayMetrics.heightPixels

    override fun add(view: View, x: Int, y: Int, width: Int, height: Int) {
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        windows.addView(view, params)
    }

    override fun remove(view: View) = windows.removeViewImmediate(view)
}

// The builder's preview: the same views inside a layout, which clips them to its bounds
class LayoutHost(private val layout: FrameLayout) : OverlayHost {
    override val width get() = layout.width
    override val height get() = layout.height

    override fun add(view: View, x: Int, y: Int, width: Int, height: Int) {
        layout.addView(view, FrameLayout.LayoutParams(width, height).apply {
            leftMargin = x
            topMargin = y
        })
    }

    override fun remove(view: View) = layout.removeView(view)
}
