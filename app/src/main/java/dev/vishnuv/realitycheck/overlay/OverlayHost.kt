package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import dev.vishnuv.realitycheck.stats.Stats

// Where SceneOverlay puts its views: overlay windows over the reel app, or a plain layout in the builder's
// preview. Positions are pixels from the host's top left, and may run off it; a width of MATCH_PARENT spans the host.
interface OverlayHost {
    val width: Int
    val height: Int

    fun add(view: View, x: Int, y: Int, width: Int, height: Int, touchable: Boolean = false)

    fun move(view: View, x: Int, y: Int)

    fun remove(view: View)
}

// Accessibility overlay windows: not focusable, and not touchable unless asked. Screen coordinates throughout:
// system bars and the cutout don't shift a window, and it may run off screen.
class WindowHost(private val context: Context) : OverlayHost {
    private val windows = context.getSystemService(WindowManager::class.java)

    override val width get() = context.resources.displayMetrics.widthPixels
    override val height get() = context.resources.displayMetrics.heightPixels

    override fun add(view: View, x: Int, y: Int, width: Int, height: Int, touchable: Boolean) {
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
        guarded("overlay window not added") { windows.addView(view, params) }
    }

    override fun move(view: View, x: Int, y: Int) = guarded("overlay window not moved") {
        val params = view.layoutParams as WindowManager.LayoutParams
        params.x = x
        params.y = y
        windows.updateViewLayout(view, params)
    }

    override fun remove(view: View) = guarded("overlay window not removed") { windows.removeViewImmediate(view) }

    // As the service goes away its window token dies, and the window manager throws (BadTokenException, a view
    // not attached): the scene just isn't drawn, never a crash
    private inline fun guarded(where: String, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Stats.error(where, e)
        }
    }
}

// The builder's preview: the same views inside a layout, which clips them to its bounds
class LayoutHost(private val layout: FrameLayout) : OverlayHost {
    override val width get() = layout.width
    override val height get() = layout.height

    override fun add(view: View, x: Int, y: Int, width: Int, height: Int, touchable: Boolean) {
        layout.addView(view, FrameLayout.LayoutParams(width, height).apply {
            leftMargin = x
            topMargin = y
        })
    }

    override fun move(view: View, x: Int, y: Int) {
        view.layoutParams = (view.layoutParams as FrameLayout.LayoutParams).apply {
            leftMargin = x
            topMargin = y
        }
    }

    override fun remove(view: View) = layout.removeView(view)
}
