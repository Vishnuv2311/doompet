package dev.vishnuv.realitycheck.scene

import kotlin.math.atan2

// Points inside a dead pet's body, fractions of its square frame, as x,y pairs
class StuckBody(val centerX: Float, val centerY: Float, val points: FloatArray)

class StuckArrow(val x: Float, val y: Float, val angle: Float)

const val MAX_STUCK_ARROWS = 24

// One arrow per reel counted today, at the body's first points (the generator orders them so any first
// N are spread over the whole body). Each one flew in toward the body's center: angle is its direction
// of travel in degrees, y down.
fun stuckArrows(body: StuckBody, count: Int): List<StuckArrow> =
    (0 until minOf(count, body.points.size / 2, MAX_STUCK_ARROWS)).map { i ->
        val x = body.points[2 * i]
        val y = body.points[2 * i + 1]
        StuckArrow(x, y, Math.toDegrees(atan2(body.centerY - y, body.centerX - x).toDouble()).toFloat())
    }
