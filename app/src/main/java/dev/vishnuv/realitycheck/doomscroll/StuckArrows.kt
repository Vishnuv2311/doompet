package dev.vishnuv.realitycheck.doomscroll

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign

// Past this the body is covered anyway; drawing more only costs frames
const val MAX_STUCK_ARROWS = 150

private const val FAN = 0.55f

/** Where arrows can stick in one pet's dead pose, from StuckArrowPoints (fractions of the pet frame). */
class StuckBody(val centerX: Float, val centerY: Float, private val points: FloatArray) {
    val size get() = points.size / 2
    fun x(i: Int) = points[2 * i]
    fun y(i: Int) = points[2 * i + 1]
}

/** Entry point in the pet frame (0..1) and the rotation, in degrees, of an up-pointing tail. */
data class StuckArrow(val x: Float, val y: Float, val rotation: Float)

/**
 * One arrow per reel counted today, stuck all over the dead body. Arrows keep their spot as more
 * reels add new ones, and each tail leans out from the body's middle, never down into the ground.
 */
fun stuckArrows(body: StuckBody, count: Int): List<StuckArrow> =
    List(minOf(count, body.size, MAX_STUCK_ARROWS).coerceAtLeast(0)) { i ->
        val x = body.x(i)
        val y = body.y(i)
        val outward = Math.toDegrees(atan2((x - body.centerX).toDouble(), -(y - body.centerY).toDouble())).toFloat()
        // A fixed per-arrow wobble so neighbours don't line up
        val tilted = outward + ((i * 73) % 41 - 20)
        val wrapped = ((tilted + 540f) % 360f) - 180f
        // Mirror a downward tail up across the horizontal
        val upward = if (abs(wrapped) > 90f) sign(wrapped) * (180f - abs(wrapped)) else wrapped
        // The poses lie flat, so straight out from the middle is mostly sideways; fan the tails up instead
        StuckArrow(x, y, upward * FAN)
    }
