package dev.vishnuv.realitycheck.doomscroll.service

import kotlin.math.atan2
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

// A curved, homing flight: launches from a random screen edge and bends in onto the animal
data class HomingPath(
    val fromX: Float, val fromY: Float,
    val ctrlX: Float, val ctrlY: Float,
    val toX: Float, val toY: Float,
) {
    fun point(t: Float): Pair<Float, Float> {
        val u = 1 - t
        return (u * u * fromX + 2 * u * t * ctrlX + t * t * toX) to (u * u * fromY + 2 * u * t * ctrlY + t * t * toY)
    }

    // Rotation of the up-pointing arrow so it faces along the curve
    fun rotation(t: Float): Float {
        val dx = 2 * (1 - t) * (ctrlX - fromX) + 2 * t * (toX - ctrlX)
        val dy = 2 * (1 - t) * (ctrlY - fromY) + 2 * t * (toY - ctrlY)
        return arrowRotationDegrees(0f, 0f, dx, dy)
    }

    companion object {
        fun random(random: Random, screenW: Int, screenH: Int, toX: Float, toY: Float): HomingPath {
            val (fromX, fromY) = when (random.nextInt(3)) {
                0 -> random.nextFloat() * screenW to screenH.toFloat()
                1 -> 0f to screenH * (0.45f + 0.55f * random.nextFloat())
                else -> screenW.toFloat() to screenH * (0.45f + 0.55f * random.nextFloat())
            }
            val dx = toX - fromX
            val dy = toY - fromY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            // Push the control point sideways off the straight line so the arrow swerves in
            val bend = dist * (0.35f + 0.35f * random.nextFloat()) * if (random.nextBoolean()) 1 else -1
            val ctrlX = (fromX + toX) / 2 - dy / dist * bend
            val ctrlY = (fromY + toY) / 2 + dx / dist * bend
            return HomingPath(fromX, fromY, ctrlX, ctrlY, toX, toY)
        }
    }
}
