package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import dev.vishnuv.realitycheck.scene.Arc
import dev.vishnuv.realitycheck.scene.DEFAULT_VICTIM_Y
import dev.vishnuv.realitycheck.scene.LifeScheduler
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.VolleyAction
import dev.vishnuv.realitycheck.scene.VolleyPlanner

// Owns the scene's overlay windows (or, in the builder's preview, the same views in a layout); main
// thread only. The target window stays while a reel app is in
// front; the volley window (a band across the screen at the target's height, not the full screen) is
// added for a volley and removed as soon as it settles. One frame clock drives volleys, reactions and
// life moments and stops when all of them have settled. Life moments are timed by a delayed callback,
// so between them nothing is scheduled or redrawn.
class SceneOverlay(
    context: Context,
    private val host: OverlayHost,
    scene: Scene,
    private val targetPx: Int,
    // Whether the phone can afford motion right now (battery saver, temperature); asked once per moment
    private val motion: () -> Motion,
) : ScenePlayer {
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

    private val targetX = (MARGIN_DP * density).toInt()
    private var targetY = 0

    override fun show(count: Int, limit: Int) {
        this.limit = limit
        target.show(count, limit)
        if (showing) return
        targetY = (host.height * TARGET_Y).toInt()
        host.add(target.view, targetX, targetY, targetPx, targetPx)
        showing = true
        scheduleLife()
    }

    override fun hide() {
        if (!showing) return
        main.removeCallbacks(lifeTick)
        endVolley()
        clock.stop()
        host.remove(target.view)
        showing = false
    }

    override fun release() {
        hide()
        target.release()
    }

    override fun hit(count: Int, limit: Int, motion: Motion, spaced: Boolean) {
        // Built-in scenes have no fewer frames to fall back on: battery saver stops them, as before
        val animate = motion == Motion.FULL
        this.limit = limit
        when (if (showing) planner.onHit(now(), animate, always = !spaced || count == limit) else VolleyAction.COUNT_ONLY) {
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
        if (!clock.running && motion() == Motion.FULL) {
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
        val toX = targetX + hx
        val toY = hy + targetPx * BAND_ABOVE
        val fromX = host.width + projectile.bitmap.width.toFloat()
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
            host.remove(volley)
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
        host.add(volley, 0, targetY - (targetPx * BAND_ABOVE).toInt(), ViewGroup.LayoutParams.MATCH_PARENT, bandHeight)
        volleyShowing = true
    }

    // Same time base as Choreographer's frame times
    private fun now() = System.nanoTime() / 1_000_000

    companion object {
        // Every scene's widget, built-in or made (decision 18 of the living scenes design)
        const val TARGET_DP = 80
        internal const val MARGIN_DP = 8
        // Target's top as a fraction of the screen height: left side, clear of the reel apps' buttons
        internal const val TARGET_Y = DEFAULT_VICTIM_Y
        // The volley band reaches this many target heights above the target, for the arc
        private const val BAND_ABOVE = 0.6f
        private const val MAX_SHOTS = 3
        private const val SHOT_SPACING_MS = 140L
    }
}
