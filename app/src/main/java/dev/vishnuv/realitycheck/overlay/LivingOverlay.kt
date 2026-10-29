package dev.vishnuv.realitycheck.overlay

import android.content.Context
import dev.vishnuv.realitycheck.scene.living.Edge
import dev.vishnuv.realitycheck.scene.living.Geometry
import dev.vishnuv.realitycheck.scene.living.LivingSim
import dev.vishnuv.realitycheck.scene.living.arcLift
import dev.vishnuv.realitycheck.scene.living.flightSizeDp
import dev.vishnuv.realitycheck.scene.living.throwerSizeDp
import kotlin.math.hypot

// Plays a living scene: a target window around the widget for as long as a reel app is in front, and a
// volley window from the volley's screen edge to the widget only while a volley plays. One frame clock
// runs at the rate LivingSim asks for and stops when nothing moves. Main thread only.
class LivingOverlay(
    private val context: Context,
    private val host: OverlayHost,
    private val scene: LivingScene,
    private val widgetPx: Int,
    private val canAnimate: () -> Boolean,
    // Keep scenes moving: the idle loop never ends (2 fps)
    private val alwaysOn: Boolean = false,
) : ScenePlayer {
    private val density = context.resources.displayMetrics.density
    private val effects = EffectArt.create()
    private val clock = FrameClock(frameDelayMs = { sim?.frameDelayMs(now()) ?: 0L }, onFrame = ::onFrame)

    private var sim: LivingSim? = null
    private var target: LivingTargetView? = null
    private var volley: LivingVolleyView? = null
    private var geo: Geometry? = null
    private var showing = false
    private var volleyShowing = false
    private var volleyEdge: Edge? = null
    private var count = -1
    private var limit = -1

    override fun show(count: Int, limit: Int) {
        if (!showing) {
            build()
            val g = geo ?: return
            val target = target ?: return
            host.add(target, winLeft(g).toInt(), winTop(g).toInt(), (winRight(g) - winLeft(g)).toInt(), (winBottom(g) - winTop(g)).toInt())
            showing = true
            this.count = -1
        }
        if (count == this.count && limit == this.limit) return
        this.count = count
        this.limit = limit
        val now = now()
        sim?.start(count, limit, now)
        draw(now)
        if (canAnimate()) clock.start()
    }

    override fun hide() {
        if (!showing) return
        clock.stop()
        sim?.stop()
        endVolley()
        target?.let(host::remove)
        showing = false
    }

    override fun release() {
        hide()
        sim = null
        target = null
        volley = null
    }

    override fun hit(count: Int, limit: Int, animate: Boolean) {
        val sim = sim
        if (!showing || sim == null) return
        this.count = count
        this.limit = limit
        val now = now()
        sim.hit(count, limit, now, animate)
        if (animate) {
            if (sim.volleyActive(now)) startVolley(sim.volleyEdge)
            // Not after a slow idle frame already waiting: the throw starts now
            clock.startNow()
        } else {
            draw(now)
        }
    }

    // The sim and views for the host's current size, made once
    private fun build() {
        val w = host.width.toFloat()
        val h = host.height.toFloat()
        val old = geo
        if (old != null && old.screenW == w && old.screenH == h && sim != null) return
        val g = Geometry(w, h, SceneOverlay.MARGIN_DP * density, (h * SceneOverlay.TARGET_Y).toInt().toFloat(), widgetPx.toFloat(), density)
        val s = LivingSim(scene.recipe, scene.body, scene.info, g, seed = scene.id.hashCode()).also { it.alwaysOn = alwaysOn }
        geo = g
        sim = s
        target = LivingTargetView(context, scene, s, g, effects, winLeft(g), winTop(g))
        volley = LivingVolleyView(context, scene.art, s, widgetPx.toFloat(), throwerSizeDp(widgetPx / density) * density)
    }

    private fun onFrame(nowMs: Long): Boolean {
        val sim = sim ?: return false
        val moving = sim.step(nowMs)
        if (volleyShowing) {
            if (sim.volleyActive(nowMs)) {
                volley?.let { it.nowMs = nowMs; it.invalidate() }
            } else {
                endVolley()
            }
        }
        draw(nowMs)
        return moving
    }

    private fun draw(nowMs: Long) {
        target?.let { it.nowMs = nowMs; it.invalidate() }
    }

    // The volley window: the target window and the edge point, grown by the thrower and the arc's rise.
    // Added once per volley; a new edge (the next volley) replaces it.
    private fun startVolley(edge: Edge?) {
        val g = geo ?: return
        val view = volley ?: return
        edge ?: return
        if (volleyShowing && edge == volleyEdge) return
        endVolley()
        val grow = throwerSizeDp(widgetPx / density) * density + flightSizeDp(widgetPx / density) * density
        val cx = g.boxX + g.widgetPx / 2
        val cy = g.boxY + g.widgetPx / 2
        val rise = arcLift(hypot(cx - edge.x, cy - edge.y), g.widgetPx) / 2 + g.widgetPx * 0.1f
        val left = minOf(winLeft(g), edge.x - grow).coerceAtLeast(0f).toInt().toFloat()
        val right = maxOf(winRight(g), edge.x + grow).coerceAtMost(g.screenW).toInt().toFloat()
        val top = minOf(winTop(g), edge.y - grow, minOf(edge.y, g.boxY) - rise).coerceAtLeast(0f).toInt().toFloat()
        val bottom = maxOf(winBottom(g), edge.y + grow).coerceAtMost(g.screenH).toInt().toFloat()
        view.originX = left
        view.originY = top
        host.add(view, left.toInt(), top.toInt(), (right - left).toInt(), (bottom - top).toInt())
        volleyShowing = true
        volleyEdge = edge
    }

    private fun endVolley() {
        if (!volleyShowing) return
        volley?.let(host::remove)
        volleyShowing = false
        volleyEdge = null
    }

    // The target window around the widget: room for what falls off, piles up or rises from it
    // (whole pixels, so the view's origin matches the window's)
    private fun winLeft(g: Geometry) = (g.boxX - 0.5f * g.widgetPx).coerceAtLeast(0f).toInt().toFloat()
    private fun winRight(g: Geometry) = (g.boxX + 1.5f * g.widgetPx).toInt().toFloat()
    private fun winTop(g: Geometry) = (g.boxY - 0.7f * g.widgetPx).coerceAtLeast(0f).toInt().toFloat()
    private fun winBottom(g: Geometry) = (g.boxY + 1.2f * g.widgetPx).toInt().toFloat()

    // Same time base as Choreographer's frame times
    private fun now() = System.nanoTime() / 1_000_000
}
