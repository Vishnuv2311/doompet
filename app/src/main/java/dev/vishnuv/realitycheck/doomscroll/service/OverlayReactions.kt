package dev.vishnuv.realitycheck.doomscroll.service

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.random.Random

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

const val DEFAULT_ANIMAL_DP = 112
const val MIN_ANIMAL_DP = 72
const val MAX_ANIMAL_DP = 280

// Pinch zoom on the overlay animal, kept large enough to see and small enough not to cover the feed
fun scaledAnimalSize(currentDp: Float, zoom: Float): Float =
    (currentDp * zoom).coerceIn(MIN_ANIMAL_DP.toFloat(), MAX_ANIMAL_DP.toFloat())

// Speech bubble centred above the animal, or below it when the animal sits at the top; kept on screen
fun bubblePosition(animalX: Int, animalY: Int, animalSize: Int, bubbleW: Int, bubbleH: Int, screenW: Int): Pair<Int, Int> {
    val x = (animalX + animalSize / 2 - bubbleW / 2).coerceIn(0, (screenW - bubbleW).coerceAtLeast(0))
    val above = animalY - bubbleH
    return x to if (above >= 0) above else animalY + animalSize
}

// A homing flight: launches just off screen roughly aimed at the animal, swings in on one broad
// curve, and finishes with a straight final approach (cubic bezier)
data class HomingPath(
    val fromX: Float, val fromY: Float,
    val c1X: Float, val c1Y: Float,
    val c2X: Float, val c2Y: Float,
    val toX: Float, val toY: Float,
) {
    fun point(t: Float): Pair<Float, Float> {
        val u = 1 - t
        val a = u * u * u
        val b = 3 * u * u * t
        val c = 3 * u * t * t
        val d = t * t * t
        return (a * fromX + b * c1X + c * c2X + d * toX) to (a * fromY + b * c1Y + c * c2Y + d * toY)
    }

    // Rotation of the up-pointing arrow so it faces along the path tangent
    fun rotation(t: Float): Float {
        val u = 1 - t
        val dx = 3 * u * u * (c1X - fromX) + 6 * u * t * (c2X - c1X) + 3 * t * t * (toX - c2X)
        val dy = 3 * u * u * (c1Y - fromY) + 6 * u * t * (c2Y - c1Y) + 3 * t * t * (toY - c2Y)
        return arrowRotationDegrees(0f, 0f, dx, dy)
    }

    companion object {
        private const val OFFSCREEN = 40f

        fun random(random: Random, screenW: Int, screenH: Int, toX: Float, toY: Float, approach: Float): HomingPath {
            val (fromX, fromY) = when (random.nextInt(3)) {
                0 -> random.nextFloat() * screenW to screenH + OFFSCREEN
                1 -> -OFFSCREEN to screenH * (0.45f + 0.55f * random.nextFloat())
                else -> screenW + OFFSCREEN to screenH * (0.45f + 0.55f * random.nextFloat())
            }
            val dist = hypot(toX - fromX, toY - fromY).coerceAtLeast(1f)
            // Initial heading within 10-25 degrees of the target, to either side
            val turn = Math.toRadians(((10 + 15 * random.nextFloat()) * if (random.nextBoolean()) 1 else -1).toDouble())
            val base = atan2(toY - fromY, toX - fromX)
            val c1X = fromX + (cos(base + turn) * dist * 0.45).toFloat()
            val c1Y = fromY + (sin(base + turn) * dist * 0.45).toFloat()
            // Final leg: straight in from the direction of the first control point
            val back = hypot(c1X - toX, c1Y - toY).coerceAtLeast(1f)
            val c2X = toX + (c1X - toX) / back * approach
            val c2Y = toY + (c1Y - toY) / back * approach
            return HomingPath(fromX, fromY, c1X, c1Y, c2X, c2Y, toX, toY)
        }
    }
}

// Longer flights take a little longer, but speed never eases out before contact
fun flightMillis(distance: Float, screenH: Int): Int =
    450 + (200 * (distance / screenH).coerceIn(0f, 1f)).roundToInt()

// Length of the "death" marker (170 frames at 30 fps); nothing may interrupt it once it starts
const val DEATH_SEQUENCE_MS = 5_700L

// Further reels on an already-dead animal jolt it, but not while its death is still playing
fun shouldPlayReaction(reaction: Reaction, deathStartedAt: Long?, now: Long): Boolean =
    reaction != Reaction.JOLT || deathStartedAt == null || now - deathStartedAt >= DEATH_SEQUENCE_MS
