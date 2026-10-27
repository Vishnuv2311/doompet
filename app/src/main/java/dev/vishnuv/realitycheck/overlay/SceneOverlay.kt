package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import dev.vishnuv.realitycheck.scene.Arc
import dev.vishnuv.realitycheck.scene.LifeScheduler
import dev.vishnuv.realitycheck.scene.VolleyAction
import dev.vishnuv.realitycheck.scene.VolleyPlanner

// Owns the scene's overlay windows; main thread only. The target window stays while a reel app is in
// front; the volley window (a band across the screen at the target's height, not the full screen) is
// added for a volley and removed as soon as it settles. One frame clock drives volleys, reactions and
// life moments and stops when all of them have settled. Life moments are timed by a delayed callback,
// so between them nothing is scheduled or redrawn.
class SceneOverlay(
    private val context: Context,
    scene: Scene,
    private val targetPx: Int,
    // Whether the phone can afford motion right now (battery saver, temperature); asked once per moment
    private val canAnimate: () -> Boolean,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val target = scene.target
    private val projectile = scene.projectile
    private val volley = VolleyView(context, projectile)
    private val planner = VolleyPlanner(MAX_SHOTS)
    // Every frame costs CPU (about 5 ms across threads on a Pixel 8), so each kind of motion gets only the
    // rate it needs: flying shots about 24 fps, reactions about 15, life moments about 12
    private val clock = FrameClock(
        frameDelayMs = {
            when {
                volleyShowing -> FrameClock.FAST_FRAME_DELAY_MS
                target.reacting(now()) -> FrameClock.REACT_FRAME_DELAY_MS
                else -> FrameClock.SLOW_FRAME_DELAY_MS
            }
        },
        onFrame = ::onFrame,
    )
    private val life = LifeScheduler(target.life)
    private val main = Handler(Looper.getMainLooper())
    private val lifeTick = Runnable(::liveAMoment)
    private var showing = false
    private var volleyShowing = false
    private var limit = 1
    private var lastLaunch = 0L
    private var incoming = false

    private val targetParams = params(targetPx, targetPx).apply {
        gravity = Gravity.TOP or Gravity.START
        x = (MARGIN_DP * density).toInt()
    }

    fun show(count: Int, limit: Int) {
        this.limit = limit
        target.show(count, limit)
        if (showing) return
        targetParams.y = (screenHeight() * TARGET_Y).toInt()
        windows.addView(target.view, targetParams)
        showing = true
        scheduleLife()
    }

    fun hide() {
        if (!showing) return
        main.removeCallbacks(lifeTick)
        endVolley()
        clock.stop()
        windows.removeViewImmediate(target.view)
        showing = false
    }

    // The overlay is being replaced (another scene was picked) or the service stops
    fun release() {
        hide()
        target.release()
    }

    // A reel was counted; animate tells whether the phone can afford motion right now
    fun hit(count: Int, limit: Int, animate: Boolean) {
        this.limit = limit
        when (if (showing) planner.onHit(animate) else VolleyAction.COUNT_ONLY) {
            VolleyAction.COUNT_ONLY -> target.show(count, limit)
            VolleyAction.START -> {
                addVolleyWindow()
                setIncoming(true)
                launch(count, now())
                clock.start()
            }
            VolleyAction.ADD_SHOT -> launch(count, maxOf(now(), lastLaunch + SHOT_SPACING_MS))
        }
    }

    private fun scheduleLife() {
        main.removeCallbacks(lifeTick)
        if (showing) main.postDelayed(lifeTick, life.nextDelayMs(target.health))
    }

    // One short move, only while nothing else is going on and the phone can afford it
    private fun liveAMoment() {
        if (!clock.running && canAnimate()) {
            life.nextMoment(target.health, target.final, target.hasAlt)?.let {
                target.startMoment(it, now())
                clock.start()
            }
        }
        scheduleLife()
    }

    private fun launch(count: Int, at: Long) {
        lastLaunch = at
        val (hx, hy) = target.hitPoint(count, limit)
        // Into band coordinates: the band starts at the screen's left edge, BAND_ABOVE target heights higher
        val toX = targetParams.x + hx
        val toY = hy + targetPx * BAND_ABOVE
        val fromX = screenWidth() + projectile.bitmap.width.toFloat()
        val fromY = targetPx * (BAND_ABOVE + 0.2f)
        volley.shots += VolleyView.Shot(at, Arc(fromX, fromY, toX, toY, apex = targetPx * 0.45f), count)
    }

    private fun onFrame(nowMs: Long): Boolean {
        var flying = false
        if (volleyShowing) {
            volley.nowMs = nowMs
            for (shot in volley.shots) {
                if (shot.landed) continue
                if (nowMs - shot.launchMs >= VolleyView.FLIGHT_MS) {
                    shot.landed = true
                    target.show(shot.count, limit, animate = true)
                    target.impact(nowMs)
                } else flying = true
            }
            volley.invalidate()
            if (!flying) endVolley()
        }
        val moving = target.step(nowMs)
        return flying || moving
    }

    private fun endVolley() {
        volley.shots.clear()
        setIncoming(false)
        planner.onVolleyEnd()
        if (volleyShowing) {
            windows.removeViewImmediate(volley)
            volleyShowing = false
        }
    }

    private fun setIncoming(on: Boolean) {
        if (incoming == on) return
        incoming = on
        target.incoming(on, now())
    }

    private fun addVolleyWindow() {
        if (volleyShowing) return
        val bandHeight = (targetPx * (1 + BAND_ABOVE)).toInt()
        val band = params(WindowManager.LayoutParams.MATCH_PARENT, bandHeight).apply {
            gravity = Gravity.TOP or Gravity.START
            y = targetParams.y - (targetPx * BAND_ABOVE).toInt()
        }
        windows.addView(volley, band)
        volleyShowing = true
    }

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    )

    private fun screenWidth() = context.resources.displayMetrics.widthPixels
    private fun screenHeight() = context.resources.displayMetrics.heightPixels

    // Same time base as Choreographer's frame times
    private fun now() = System.nanoTime() / 1_000_000

    companion object {
        const val TARGET_DP = 132
        private const val MARGIN_DP = 8
        // Target's top as a fraction of the screen height: left side, clear of the reel apps' buttons
        private const val TARGET_Y = 0.52f
        // The volley band reaches this many target heights above the target, for the arc
        private const val BAND_ABOVE = 0.6f
        private const val MAX_SHOTS = 3
        private const val SHOT_SPACING_MS = 140L
    }
}
