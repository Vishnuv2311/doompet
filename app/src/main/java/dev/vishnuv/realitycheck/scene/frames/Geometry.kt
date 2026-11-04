package dev.vishnuv.realitycheck.scene.frames

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

// Where things are on the screen, in screen pixels. The widget's top-left is (boxX, boxY).
class Geometry(val screenW: Float, val screenH: Float, val boxX: Float, val boxY: Float, val widgetPx: Float, val density: Float)

class Window(val left: Float, val top: Float, val right: Float, val bottom: Float)

// The window around the widget that stays while a reel app is in front: room for what spills out of the
// victim's frames. Whole pixels; it may run off screen, where drawing is clipped.
fun targetWindow(geo: Geometry): Window = Window(
    (geo.boxX - 0.5f * geo.widgetPx).toInt().toFloat(),
    (geo.boxY - 0.7f * geo.widgetPx).toInt().toFloat(),
    (geo.boxX + 2f * geo.widgetPx).toInt().toFloat(),
    (geo.boxY + 1.6f * geo.widgetPx).toInt().toFloat(),
)

// The square the victim's frames cover; it may start off screen, where drawing is clipped
fun stageRect(geo: Geometry, box: StageBox): Window {
    val w = geo.widgetPx
    val left = geo.boxX - box.widgetX * w
    val top = geo.boxY - box.widgetY * w
    return Window(left, top, left + box.size * w, top + box.size * w)
}

// How far right of the widget's left edge the scene draws, in widget widths
fun stageReach(box: StageBox): Float = maxOf(1f, box.size - box.widgetX)

// A start point on a screen edge; (nx, ny) points into the screen
data class Edge(val x: Float, val y: Float, val nx: Float, val ny: Float)

// A random edge from the allowed sides, at least 0.9 widget widths from the target; if every allowed side
// is closer, the farthest of them. offset > 0 starts outside the screen, < 0 inside it.
fun chooseEdge(sides: List<Side>, toX: Float, toY: Float, screenW: Float, screenH: Float, widgetPx: Float, offset: Float, random: Random): Edge {
    fun distance(side: Side) = when (side) {
        Side.LEFT -> toX
        Side.RIGHT -> screenW - toX
        Side.TOP -> toY
        Side.BOTTOM -> screenH - toY
    }
    val allowed = sides.ifEmpty { Side.entries }
    val ok = allowed.filter { distance(it) > MIN_EDGE_DISTANCE * widgetPx }.ifEmpty { listOf(allowed.maxBy(::distance)) }
    val side = ok[random.nextInt(ok.size)]
    val y = (toY + (random.nextFloat() - 0.5f) * screenH * 0.5f).coerceIn(screenH * 0.1f, screenH * 0.9f)
    val x = (toX + (random.nextFloat() - 0.5f) * screenW * 0.6f).coerceIn(screenW * 0.08f, screenW * 0.92f)
    return when (side) {
        Side.LEFT -> Edge(-offset, y, 1f, 0f)
        Side.RIGHT -> Edge(screenW + offset, y, -1f, 0f)
        Side.TOP -> Edge(x, -offset, 0f, 1f)
        Side.BOTTOM -> Edge(x, screenH + offset, 0f, -1f)
    }
}

// A point written in place, so a frame allocates nothing
class XY {
    var x = 0f
    var y = 0f

    fun set(x: Float, y: Float): XY { this.x = x; this.y = y; return this }
}

// Where a path is at progress p (0..1): a quadratic curve whose middle rises lift times its length above
// the straight line (toward the top of the screen); lift 0 is straight
fun pathPos(fromX: Float, fromY: Float, toX: Float, toY: Float, lift: Float, p: Float, out: XY): XY {
    val t = p.coerceIn(0f, 1f)
    val cx = (fromX + toX) / 2
    val cy = (fromY + toY) / 2 - lift * hypot(toX - fromX, toY - fromY)
    val u = 1 - t
    return out.set(u * u * fromX + 2 * u * t * cx + t * t * toX, u * u * fromY + 2 * u * t * cy + t * t * toY)
}

// The direction a path is heading at p, in degrees: 0 is right, positive turns down (y grows down)
fun pathAngle(fromX: Float, fromY: Float, toX: Float, toY: Float, lift: Float, p: Float): Float {
    val t = p.coerceIn(0f, 1f)
    val cx = (fromX + toX) / 2
    val cy = (fromY + toY) / 2 - lift * hypot(toX - fromX, toY - fromY)
    val dx = 2 * (1 - t) * (cx - fromX) + 2 * t * (toX - cx)
    val dy = 2 * (1 - t) * (cy - fromY) + 2 * t * (toY - cy)
    return Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
}

private const val MIN_EDGE_DISTANCE = 0.9f
