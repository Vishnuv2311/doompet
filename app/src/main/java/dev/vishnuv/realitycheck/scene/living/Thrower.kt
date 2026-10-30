package dev.vishnuv.realitycheck.scene.living

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Who throws: a small hand, kid, bow or gun peeks in at the volley's screen edge, winds up, lets go and
// slides back out, so every hit visibly comes from somewhere. Ported from the lab's launch, launcherPose
// and launcherHand. Times are milliseconds on the overlay's clock; positions are screen pixels.

const val THROW_LEAD_MS = 380L
const val THROW_GAP_MS = 300L
const val THROWER_LINGER_MS = 650L
const val THROWER_IN_MS = 200L
const val THROWER_OUT_MS = 260L

fun throwerSizeDp(widgetDp: Float): Float = 0.35f * widgetDp

// One appearance of the thrower at one edge; quick reels queue their throws behind each other
class ThrowerRun(val edge: Edge, val shownAt: Long) {
    private val queued = mutableListOf<Long>()
    val releases: List<Long> get() = queued

    // The moment this throw leaves the hand
    fun queue(now: Long): Long {
        val release = maxOf(now + THROW_LEAD_MS, (queued.lastOrNull() ?: Long.MIN_VALUE / 2) + THROW_GAP_MS)
        queued += release
        return release
    }

    val leavesAt: Long get() = (queued.lastOrNull() ?: shownAt) + THROWER_LINGER_MS

    // A new reel's throw joins this run until the thrower starts to leave; after that a new run begins
    fun takesThrows(now: Long): Boolean = now < leavesAt

    fun showing(now: Long): Boolean = now < leavesAt + THROWER_OUT_MS
}

// rotation in degrees; flip mirrors the art so it faces the victim. Written in place each frame.
class ThrowerPose(var x: Float = 0f, var y: Float = 0f, var rotation: Float = 0f, var flip: Boolean = false, var alpha: Float = 0f)

// aimX, aimY: the centre of the widget it throws at
fun throwerPose(run: ThrowerRun, spec: ThrowerSpec, now: Long, sizePx: Float, widgetPx: Float, aimX: Float, aimY: Float): ThrowerPose =
    throwerPose(run, spec, now, sizePx, widgetPx, aimX, aimY, ThrowerPose())

fun throwerPose(run: ThrowerRun, spec: ThrowerSpec, now: Long, sizePx: Float, widgetPx: Float, aimX: Float, aimY: Float, out: ThrowerPose): ThrowerPose {
    val e = run.edge
    val away = if (e.nx != 0f) -e.nx else 1f
    val inQ = easeOut(((now - run.shownAt) / THROWER_IN_MS.toFloat()).coerceIn(0f, 1f))
    val outQ = easeIn(((now - run.leavesAt) / THROWER_OUT_MS.toFloat()).coerceIn(0f, 1f))
    val slide = (1 - inQ + outQ) * widgetPx * 0.45f

    // The nearest release (an index loop: no iterator per frame)
    val releases = run.releases
    var release = Long.MAX_VALUE / 2
    for (i in releases.indices) if (abs(now - releases[i]) < abs(now - release)) release = releases[i]
    val d = (now - release).toFloat()
    var kick = 0f
    val rot = when (spec.action) {
        ThrowAction.THROW, ThrowAction.SWING -> {
            val back = if (spec.action == ThrowAction.SWING) 55f else 35f
            val fwd = if (spec.action == ThrowAction.SWING) 45f else 28f
            away * when {
                d < 0 -> back * easeOut(((d + THROW_LEAD_MS) / THROW_LEAD_MS).coerceIn(0f, 1f))
                d < 110 -> lerp(back, -fwd, easeOut(d / 110))
                else -> -fwd * (1 - (d - 110) / 300).coerceIn(0f, 1f)
            }
        }
        ThrowAction.FLICK -> away * when {
            d < 0 -> 10 * ((d + 200) / 200).coerceIn(0f, 1f)
            d < 90 -> lerp(10f, -25f, d / 90)
            else -> -25 * (1 - (d - 90) / 250).coerceIn(0f, 1f)
        }
        ThrowAction.SHOOT -> {
            kick = if (d >= 0 && d < 200) sin(PI.toFloat() * d / 200) else 0f
            10 * kick * away
        }
        ThrowAction.DROP -> if (d >= 0 && d < 300) 28 * sin(PI.toFloat() * d / 300) * away else 0f
        ThrowAction.NONE -> 0f
    }

    // Art that points one way turns to aim at the widget (mirrored if it points away); a front view only tilts
    var aim = 0f
    var flip = false
    FACING[spec.faces]?.let { faces ->
        val want = atan2(aimY - e.y, aimX - e.x)
        var f = faces
        if (cos(want) * cos(f) < 0) { flip = true; f = PI.toFloat() - f }
        aim = atan2(sin(want - f), cos(want - f)).coerceIn(-MAX_AIM, MAX_AIM)
    }

    // It stands behind the point it lets go from, along the edge's inward direction
    val behind = sizePx * 0.3f + slide + kick * widgetPx * 0.05f
    out.x = e.x - e.nx * behind
    out.y = e.y - e.ny * behind + if (e.ny == 0f) sizePx * 0.12f else 0f
    out.rotation = Math.toDegrees(aim.toDouble()).toFloat() + rot
    out.flip = flip
    out.alpha = minOf(inQ, 1 - outQ)
    return out
}

// The thrown thing shows in the hand for the end of the wind-up
fun heldUntilRelease(release: Long, now: Long): Boolean = now < release && release - now < THROW_LEAD_MS - 120

// Where the art points, as an angle (y down); a front view has none
private val FACING = mapOf(
    Facing.LEFT to PI.toFloat(), Facing.RIGHT to 0f, Facing.UP_RIGHT to (-PI / 4).toFloat(), Facing.UP_LEFT to (-3 * PI / 4).toFloat(),
)
private const val MAX_AIM = 0.9f
