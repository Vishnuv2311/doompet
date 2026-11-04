package dev.vishnuv.realitycheck.overlay

import android.content.Context
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.frames.Edge
import dev.vishnuv.realitycheck.scene.frames.FramePlayer
import dev.vishnuv.realitycheck.scene.frames.Geometry
import dev.vishnuv.realitycheck.scene.frames.stageReach
import dev.vishnuv.realitycheck.scene.frames.stageRect
import dev.vishnuv.realitycheck.scene.frames.targetWindow
import kotlin.math.hypot

// Plays a frame scene: a target window around the widget for as long as a reel app is in front, and a
// volley window from the volley's screen edge to the widget only while a volley plays. One frame clock runs
// at the rate FramePlayer asks for and stops when nothing changes. Main thread only.
class FrameOverlay(
    private val context: Context,
    private val host: OverlayHost,
    private val scene: FrameScene,
    private val widgetPx: Int,
    private val motion: () -> Motion,
    // Keep scenes moving: the idle clip never stops
    private val alwaysOn: Boolean = false,
) : ScenePlayer {
    private val density = context.resources.displayMetrics.density
    private val clock = FrameClock(frameDelayMs = ::frameDelay, onFrame = ::onFrame)

    private var player: FramePlayer? = null
    private var target: FrameTargetView? = null
    private var volley: FrameVolleyView? = null
    private var geo: Geometry? = null
    private var showing = false
    private var volleyShowing = false
    private var volleyEdge: Edge? = null
    private var count = -1
    private var limit = -1
    // Set by moveTo; otherwise the default spot
    private var placedX: Int? = null
    private var placedY: Int? = null
    // The count last reported through onCount, and the motion of the last hit
    private var reported = -1
    private var lastMotion = Motion.FULL

    override val rightReach = stageReach(scene.file.box)
    override var onCount: ((count: Int, limit: Int, animated: Boolean) -> Unit)? = null
    override var rider: ClockRider? = null

    override fun show(count: Int, limit: Int) {
        if (!showing) {
            build()
            val g = geo ?: return
            val target = target ?: return
            val w = targetWindow(g)
            host.add(target, w.left.toInt(), w.top.toInt(), (w.right - w.left).toInt(), (w.bottom - w.top).toInt())
            showing = true
            this.count = -1
        }
        if (count == this.count && limit == this.limit) return
        this.count = count
        this.limit = limit
        // Power state is read once here and once per hit: battery saver plays the fewest frames
        val m = motion()
        player?.let { it.fewest = m == Motion.FEWEST; it.start(count, limit, now()) }
        reported = count
        target?.invalidate()
        if (m != Motion.OFF) clock.start()
    }

    override fun hide() {
        if (!showing) return
        clock.stop()
        player?.stop()
        endVolley()
        target?.let(host::remove)
        showing = false
    }

    override fun release() {
        hide()
        player = null
        target = null
        volley = null
    }

    override fun hit(count: Int, limit: Int, motion: Motion, spaced: Boolean) {
        val animate = motion != Motion.OFF
        val player = player
        if (!showing || player == null) return
        this.count = count
        this.limit = limit
        val now = now()
        player.fewest = motion == Motion.FEWEST
        player.hit(count, limit, now, animate)
        lastMotion = motion
        reportCount(motion == Motion.FULL)
        if (animate) {
            if (player.volleyActive(now)) startVolley(player)
            // Not after a slow idle frame already waiting: the throw starts now
            clock.startNow()
        } else {
            drawTarget()
        }
    }

    override fun poke() {
        val player = player ?: return
        if (!showing) return
        val m = motion()
        if (m == Motion.OFF) return
        player.fewest = m == Motion.FEWEST
        if (player.poke(now())) clock.startNow()
    }

    override fun landAll() {
        val player = player ?: return
        if (!showing) return
        player.landNow(now())
        endVolley()
        reportCount(false)
        target?.invalidate()
    }

    override fun moveTo(x: Int, y: Int) {
        placedX = x
        placedY = y
        val old = geo ?: return
        val g = Geometry(old.screenW, old.screenH, x.toFloat(), y.toFloat(), old.widgetPx, old.density)
        geo = g
        player?.moveTo(g)
        val target = target
        if (showing && target != null) targetWindow(g).let { host.move(target, it.left.toInt(), it.top.toInt()) }
    }

    private fun reportCount(animated: Boolean) {
        val landed = player?.landedCount ?: return
        if (landed == reported) return
        reported = landed
        onCount?.invoke(landed, limit, animated)
    }

    // What the player needs, or sooner while the rider moves
    private fun frameDelay(): Long {
        val delay = player?.frameDelayMs(now()) ?: 0L
        if (rider?.moving != true) return delay
        return if (delay == 0L) FrameClock.REACT_FRAME_DELAY_MS else minOf(delay, FrameClock.REACT_FRAME_DELAY_MS)
    }

    // The player and views for the host's current size, made once
    private fun build() {
        val w = host.width.toFloat()
        val h = host.height.toFloat()
        val old = geo
        if (old != null && old.screenW == w && old.screenH == h && player != null) return
        val g = Geometry(
            w,
            h,
            placedX?.toFloat() ?: (SceneOverlay.MARGIN_DP * density),
            placedY?.toFloat() ?: (h * SceneOverlay.TARGET_Y).toInt().toFloat(),
            widgetPx.toFloat(),
            density,
        )
        val p = FramePlayer(scene.file, g, seed = scene.id.hashCode()).also { it.alwaysOn = alwaysOn }
        val win = targetWindow(g)
        geo = g
        player = p
        target = FrameTargetView(context, scene, p, g, win.left, win.top)
        volley = FrameVolleyView(context, scene, p)
    }

    private fun onFrame(nowMs: Long): Boolean {
        val player = player ?: return false
        val moving = player.step(nowMs)
        if (volleyShowing) {
            if (player.volleyActive(nowMs)) volley?.invalidate() else endVolley()
        }
        drawTarget()
        reportCount(lastMotion == Motion.FULL)
        val riding = rider?.step(nowMs) == true
        return moving || riding
    }

    // Held frames cost nothing: the target redraws only when the victim's frame changes
    private fun drawTarget() {
        val target = target ?: return
        if (player?.victimFrame != target.drawnFrame) target.invalidate()
    }

    // The volley window: the target window, the edge grown by what stands or starts there, the arc's rise,
    // and where an after part ends. Added once per volley; a new edge (the next volley) replaces it.
    private fun startVolley(player: FramePlayer) {
        val g = geo ?: return
        val view = volley ?: return
        val edge = player.volleyEdge ?: return
        if (volleyShowing && edge == volleyEdge) return
        endVolley()
        val toss = scene.file.toss ?: return
        val thrownPx = toss.thrown.size * g.widgetPx
        val grow = maxOf((toss.thrower?.size ?: 0f) * g.widgetPx, thrownPx)
        val rise = toss.thrown.lift * hypot(player.hitX - edge.x, player.hitY - edge.y) / 2 + thrownPx
        val side = stageRect(g, scene.file.box).let { it.right - it.left }
        val afterX = player.hitX + (toss.after?.dx ?: 0f) * side
        val afterY = player.hitY + (toss.after?.dy ?: 0f) * side
        val w = targetWindow(g)
        val left = minOf(w.left, edge.x - grow, afterX - thrownPx).coerceAtLeast(0f).toInt().toFloat()
        val right = maxOf(w.right, edge.x + grow, afterX + thrownPx).coerceAtMost(g.screenW).toInt().toFloat()
        val top = minOf(w.top, edge.y - grow, minOf(edge.y, player.hitY) - rise, afterY - thrownPx).coerceAtLeast(0f).toInt().toFloat()
        val bottom = maxOf(w.bottom, edge.y + grow, afterY + thrownPx).coerceAtMost(g.screenH).toInt().toFloat()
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

    // Same time base as Choreographer's frame times
    private fun now() = System.nanoTime() / 1_000_000
}
