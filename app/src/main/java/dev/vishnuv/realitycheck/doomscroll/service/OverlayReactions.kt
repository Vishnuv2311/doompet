package dev.vishnuv.realitycheck.doomscroll.service

import kotlin.math.atan2

enum class Reaction { HIT, DEATH, JOLT }

// A dead animal never revives; further reels only make it jolt
fun reactionFor(justDied: Boolean, wasDead: Boolean): Reaction = when {
    justDied -> Reaction.DEATH
    wasDead -> Reaction.JOLT
    else -> Reaction.HIT
}

// Degrees to rotate an up-pointing arrow so it faces the target; screen y grows downward
fun arrowRotationDegrees(fromX: Float, fromY: Float, toX: Float, toY: Float): Float =
    Math.toDegrees(atan2((toX - fromX).toDouble(), (fromY - toY).toDouble())).toFloat()
