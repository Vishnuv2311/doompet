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
