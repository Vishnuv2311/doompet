package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.scene.COUNT_HEIGHT
import dev.vishnuv.realitycheck.scene.COUNT_OVERLAP
import dev.vishnuv.realitycheck.scene.CountRoll
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.SNAP_MS
import dev.vishnuv.realitycheck.scene.VICTIM_BOTTOM_CLEAR_DP
import dev.vishnuv.realitycheck.scene.VICTIM_TOP_CLEAR_DP
import dev.vishnuv.realitycheck.scene.VictimBounds
import dev.vishnuv.realitycheck.scene.VictimGestures
import dev.vishnuv.realitycheck.scene.VictimSpot
import dev.vishnuv.realitycheck.scene.snapX

// What the service drives over reel apps: the scene, plus a touch square over the widget and today's count under
// it. Only that square takes touches, so everywhere else the reel app gets them. Windows move only during a drag
// and its snap; a reel counted meanwhile starts no throw. DoomPet's own screens use a ScenePlayer directly, with
// no count and no gestures. Main thread only.
class VictimOverlay(
    context: Context,
    private val host: OverlayHost,
    private val scene: ScenePlayer,
    private val widgetPx: Int,
    private var spot: VictimSpot,
    private val onMoved: (VictimSpot) -> Unit,
    private val onResize: () -> Unit,
    private val onOpen: () -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private val countPx = (widgetPx * COUNT_HEIGHT).toInt()
    // From the widget's top to the count window's
    private val countBelow = widgetPx - (widgetPx * COUNT_OVERLAP).toInt()
    private val roll = CountRoll()
    private val countView = CountView(context, roll, widgetPx)
    // Tester builds only: the version above the pet
    private val tag = if (BuildConfig.TESTER) VersionTag(context) else null
    private val main = Handler(Looper.getMainLooper())
    private val tick = Runnable {
        gestures.tick(SystemClock.uptimeMillis())
        scheduleTick()
    }
    private val snapClock = FrameClock(onFrame = ::snapFrame)

    private var showing = false
    private var bounds: VictimBounds? = null
    private var x = 0
    private var y = 0
    // A drag or its snap is moving the windows
    private var moving = false
    private var grabX = 0
    private var grabY = 0
    private var snapFrom = 0
    private var snapTo = 0
    private var snapStart = 0L

    private val gestures: VictimGestures = VictimGestures(
        ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        ViewConfiguration.getDoubleTapTimeout().toLong(),
        ViewConfiguration.getLongPressTimeout().toLong(),
        object : VictimGestures.Listener {
            override fun poke() {
                touch.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                scene.poke()
            }

            override fun resize() {
                touch.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onResize()
            }

            override fun open() {
                touch.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onOpen()
            }

            override fun dragStart() {
                snapClock.stop()
                moving = true
                scene.landAll()
                grabX = x
                grabY = y
            }

            override fun dragBy(dx: Float, dy: Float) {
                val to = bounds?.clamp(grabX + dx, grabY + dy) ?: return
                place(to.x, to.y)
            }

            override fun drop() {
                val bounds = bounds ?: return
                spot = bounds.drop(x, y).also(onMoved)
                snapFrom = x
                snapTo = bounds.px(spot).x
                snapStart = now()
                snapClock.startNow()
            }
        },
    )

    // Invisible: it only hears the finger. A second finger ends the gesture until the next press.
    @SuppressLint("ClickableViewAccessibility")
    private val touch: View = object : View(context) {
        private var ignoring = false

        init {
            setWillNotDraw(true)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            // The square sits inside the back gesture's zone: a drag from its outer edge is a drag, not Back
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                systemGestureExclusionRects = listOf(Rect(0, 0, widgetPx, widgetPx))
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    ignoring = false
                    gestures.down(event.rawX, event.rawY, event.eventTime)
                }
                MotionEvent.ACTION_MOVE -> if (!ignoring) gestures.move(event.rawX, event.rawY)
                MotionEvent.ACTION_UP -> if (!ignoring) gestures.up(event.eventTime)
                MotionEvent.ACTION_POINTER_DOWN -> {
                    ignoring = true
                    gestures.cancel()
                }
                MotionEvent.ACTION_CANCEL -> gestures.cancel()
            }
            scheduleTick()
            return true
        }
    }

    init {
        scene.rider = countView
        scene.onCount = { count, limit, animated ->
            roll.landed(count, limit, animated && !moving, now())
            countView.invalidate()
        }
    }

    fun show(count: Int, limit: Int) {
        roll.set(count, limit)
        countView.invalidate()
        if (showing) {
            scene.show(count, limit)
            return
        }
        val bounds = VictimBounds(
            host.width,
            host.height,
            widgetPx,
            countPx,
            (SceneOverlay.MARGIN_DP * density).toInt(),
            (VICTIM_TOP_CLEAR_DP * density).toInt(),
            (VICTIM_BOTTOM_CLEAR_DP * density).toInt(),
            (widgetPx * scene.rightReach).toInt(),
        )
        this.bounds = bounds
        val at = bounds.px(spot)
        x = at.x
        y = at.y
        scene.moveTo(x, y)
        scene.show(count, limit)
        host.add(countView, x, y + countBelow, widgetPx, countPx)
        host.add(touch, x, y, widgetPx, widgetPx, touchable = true)
        tag?.let { tagAt(it).let { (tx, ty) -> host.add(it, tx, ty, it.widthPx, it.heightPx) } }
        showing = true
    }

    fun hide() {
        if (!showing) return
        // A drag in progress drops where it is, which saves it
        gestures.cancel()
        if (snapClock.running) {
            snapClock.stop()
            place(snapTo, y)
        }
        moving = false
        main.removeCallbacks(tick)
        roll.finish()
        scene.hide()
        host.remove(countView)
        host.remove(touch)
        tag?.let(host::remove)
        showing = false
    }

    fun hit(count: Int, limit: Int, motion: Motion) {
        val before = roll.shown
        roll.hit(count, limit)
        if (roll.shown != before) countView.invalidate()
        scene.hit(count, limit, if (moving) Motion.OFF else motion)
    }

    fun release() {
        hide()
        scene.release()
    }

    private fun place(toX: Int, toY: Int) {
        x = toX
        y = toY
        scene.moveTo(x, y)
        host.move(countView, x, y + countBelow)
        host.move(touch, x, y)
        tag?.let { tagAt(it).let { (tx, ty) -> host.move(it, tx, ty) } }
    }

    // Centred above the pet, or under the count when the pet sits at the top
    private fun tagAt(tag: VersionTag): Pair<Int, Int> {
        val tx = (x + (widgetPx - tag.widthPx) / 2).coerceIn(0, maxOf(0, host.width - tag.widthPx))
        val ty = if (y >= tag.heightPx) y - tag.heightPx else y + countBelow + countPx
        return tx to ty
    }

    private fun snapFrame(nowMs: Long): Boolean {
        val elapsed = nowMs - snapStart
        place(snapX(snapFrom, snapTo, elapsed), y)
        moving = elapsed < SNAP_MS
        return moving
    }

    private fun scheduleTick() {
        main.removeCallbacks(tick)
        gestures.nextDeadline?.let { main.postDelayed(tick, (it - SystemClock.uptimeMillis()).coerceAtLeast(0)) }
    }

    // Same time base as Choreographer's frame times
    private fun now() = System.nanoTime() / 1_000_000
}
