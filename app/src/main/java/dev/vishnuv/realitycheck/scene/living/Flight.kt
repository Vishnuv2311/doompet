package dev.vishnuv.realitycheck.scene.living

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.random.Random

// How a thrown thing reaches the victim, ported from the lab's edgeFrom, flyPos and launch. Things that
// cross the screen come small from a random screen edge, never from beside the widget; positions here are
// screen pixels.

// A start point on a screen edge; (nx, ny) points into the screen
data class Edge(val x: Float, val y: Float, val nx: Float, val ny: Float)

fun crossesScreen(arrives: Arrives): Boolean = arrives in CROSSING

// A random edge at least 0.9 widget widths from the target; if every edge is closer, the farthest one.
// Drops always come from the top. offset > 0 starts outside the screen, < 0 inside it.
fun chooseEdge(
    arrives: Arrives, toX: Float, toY: Float, screenW: Float, screenH: Float, widgetPx: Float, offset: Float, random: Random,
): Edge {
    val all = listOf(Side.LEFT to toX, Side.RIGHT to screenW - toX, Side.TOP to toY, Side.BOTTOM to screenH - toY)
    // A drop falls, so it always starts at the top, however close
    val ok = if (arrives == Arrives.DROP) all.filter { it.first == Side.TOP }
    else all.filter { (_, d) -> d > MIN_EDGE_DISTANCE * widgetPx }.ifEmpty { listOf(all.maxBy { it.second }) }
    val side = ok[random.nextInt(ok.size)].first
    val y = (toY + (random.nextFloat() - 0.5f) * screenH * 0.5f).coerceIn(screenH * 0.1f, screenH * 0.9f)
    val x = (toX + (random.nextFloat() - 0.5f) * screenW * 0.6f).coerceIn(screenW * 0.08f, screenW * 0.92f)
    return when (side) {
        Side.LEFT -> Edge(-offset, y, 1f, 0f)
        Side.RIGHT -> Edge(screenW + offset, y, -1f, 0f)
        Side.TOP -> Edge(x, -offset, 0f, 1f)
        Side.BOTTOM -> Edge(x, screenH + offset, 0f, -1f)
    }
}

// Across the screen at a steady speed, so a longer trip takes longer; near the widget, short fixed times
fun flightMs(arrives: Arrives, distancePx: Float, screenW: Float, crosses: Boolean): Long {
    if (!crosses) return NEAR_MS.getValue(arrives)
    // Before layout the screen may still be 0 wide
    val ms = distancePx / (SPEED.getValue(arrives) * screenW.coerceAtLeast(1f) / 1000f)
    return ms.roundToLong().coerceIn(MIN_FLIGHT_MS, MAX_FLIGHT_MS)
}

// A point written in place, so a frame allocates nothing
class XY {
    var x = 0f
    var y = 0f

    fun set(x: Float, y: Float): XY { this.x = x; this.y = y; return this }
}

// Where the thrown thing is at progress (0..1), into out. lift: how far an arc rises above the straight line.
fun flightPos(arrives: Arrives, fromX: Float, fromY: Float, toX: Float, toY: Float, lift: Float, widgetPx: Float, progress: Float, out: XY): XY {
    val p = progress.coerceIn(0f, 1f)
    val pi = PI.toFloat()
    return when (arrives) {
        Arrives.THROW_ARC -> {
            val cx = (fromX + toX) / 2
            val cy = (fromY + toY) / 2 - lift
            val u = 1 - p
            out.set(u * u * fromX + 2 * u * p * cx + p * p * toX, u * u * fromY + 2 * u * p * cy + p * p * toY)
        }
        Arrives.SHOOT -> out.set(lerp(fromX, toX, p), lerp(fromY, toY, p) - sin(pi * p) * widgetPx * 0.03f)
        Arrives.DROP -> out.set(lerp(fromX, toX, p), lerp(fromY, toY, easeIn(p)))
        Arrives.SLIDE_IN -> out.set(lerp(fromX, toX, easeOut(p)), lerp(fromY, toY, p) - sin(pi * p) * widgetPx * 0.04f)
        Arrives.FLY_IN -> {
            // An insect's wobble across the line, dying out as it arrives
            val dx = toX - fromX
            val dy = toY - fromY
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val wob = sin(p * pi * 6) * widgetPx * 0.09f * (1 - p)
            out.set(lerp(fromX, toX, p) - dy / len * wob, lerp(fromY, toY, p) + dx / len * wob)
        }
        Arrives.PUNCH_IN -> out.set(lerp(fromX, toX, easeOut(p)), lerp(fromY, toY, easeOut(p)))
        Arrives.ZAP -> out.set(lerp(fromX, toX, p), lerp(fromY, toY, p))
    }
}

// The same as a pair, for tests and one-off use
fun flightPos(arrives: Arrives, fromX: Float, fromY: Float, toX: Float, toY: Float, lift: Float, widgetPx: Float, progress: Float): Pair<Float, Float> =
    flightPos(arrives, fromX, fromY, toX, toY, lift, widgetPx, progress, XY()).let { it.x to it.y }

// The lift of an arc from the edge: high enough to read as a throw over a long trip
fun arcLift(distancePx: Float, widgetPx: Float): Float = maxOf(0.5f * widgetPx, 0.35f * distancePx)

// Small in flight, so it crosses the reel without covering it, but never too small to see
fun flightSizeDp(widgetDp: Float): Float = maxOf(0.2f * widgetDp, MIN_FLIGHT_DP)

private enum class Side { LEFT, RIGHT, TOP, BOTTOM }

private val CROSSING = setOf(Arrives.THROW_ARC, Arrives.SHOOT, Arrives.DROP, Arrives.FLY_IN)
// Screen widths a second
private val SPEED = mapOf(Arrives.THROW_ARC to 1.3f, Arrives.SHOOT to 2.6f, Arrives.DROP to 1.5f, Arrives.FLY_IN to 0.9f)
private val NEAR_MS = mapOf(
    Arrives.THROW_ARC to 280L, Arrives.SHOOT to 170L, Arrives.DROP to 300L, Arrives.SLIDE_IN to 300L,
    Arrives.FLY_IN to 440L, Arrives.PUNCH_IN to 150L, Arrives.ZAP to 110L,
)
private const val MIN_EDGE_DISTANCE = 0.9f
private const val MIN_FLIGHT_MS = 220L
private const val MAX_FLIGHT_MS = 900L
private const val MIN_FLIGHT_DP = 16f
