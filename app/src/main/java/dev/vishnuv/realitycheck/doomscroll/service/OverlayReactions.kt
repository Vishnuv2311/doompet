package dev.vishnuv.realitycheck.doomscroll.service

import dev.vishnuv.realitycheck.doomscroll.Weapon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.random.Random

enum class Reaction { HIT, DEATH, JOLT }

// Hits never revive a dead animal; further reels knock its still body about (a jolt) without changing its pose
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
// Long press tucks the animal away at this size; still above the pinch floor so it stays easy to see
const val SMALL_ANIMAL_DP = 80

// Pinch zoom on the overlay animal, kept large enough to see and small enough not to cover the feed
fun scaledAnimalSize(currentDp: Float, zoom: Float): Float =
    (currentDp * zoom).coerceIn(MIN_ANIMAL_DP.toFloat(), MAX_ANIMAL_DP.toFloat())

// Long press shrinks the animal, or grows a small one back to its size before shrinking (default if unknown)
fun longPressAnimalSize(currentDp: Int, restoreDp: Int?): Int =
    if (currentDp > SMALL_ANIMAL_DP) SMALL_ANIMAL_DP else restoreDp ?: DEFAULT_ANIMAL_DP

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

        // edgeInset > 0 launches that far inside the side edges, and bottomInset that far above the
        // bottom, so the weapon is on screen and clear of the reel app's bottom bar
        fun random(
            random: Random, screenW: Int, screenH: Int, toX: Float, toY: Float, approach: Float,
            edgeInset: Float = -OFFSCREEN, bottomInset: Float = edgeInset,
        ): HomingPath {
            val side = edgeInset.coerceAtLeast(0f)
            val low = bottomInset.coerceAtLeast(0f)
            val (fromX, fromY) = when (random.nextInt(3)) {
                0 -> side + random.nextFloat() * (screenW - 2 * side) to screenH - bottomInset
                1 -> edgeInset to (screenH - low) * (0.45f + 0.55f * random.nextFloat())
                else -> screenW - edgeInset to (screenH - low) * (0.45f + 0.55f * random.nextFloat())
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

// The frames a marker shows when stepped at the composition's own rate, each sampled mid-frame so a
// span starting exactly where another pose's span ends never shows that pose. lottie-compose's
// useCompositionFrameRate can't be used for this: it rounds progress (0..1 over the whole file) to
// steps of 1/fps, about 35 frames here, which started "afraid" inside the dead span and idle_3 on idle_2
// A stride above 1 shows only every stride-th frame
fun markerFrames(startFrame: Float, durationFrames: Float, stride: Int = 1): List<Float> =
    (0 until durationFrames.toInt() step stride).map { startFrame + it + 0.5f }

// Length of the "death" marker (170 frames at 30 fps); nothing may interrupt it once it starts
const val DEATH_SEQUENCE_MS = 5_700L

// Further reels on an already-dead animal jolt it, but not while its death is still playing
fun shouldPlayReaction(reaction: Reaction, deathStartedAt: Long?, now: Long): Boolean =
    reaction != Reaction.JOLT || deathStartedAt == null || now - deathStartedAt >= DEATH_SEQUENCE_MS

// How each weapon fires and how hard its impact lands. Only the lead projectile's landing applies the
// reel's damage and reaction; the rest of a burst is visual. Sizes are fractions of the pet's size.
data class WeaponStyle(
    val shots: Int,
    val shotSpacingMs: Int,
    val projectileLength: Float,
    // Knock-back along the shot and a downward squash (crouch), both recovered without oscillating
    val recoil: Float,
    val squash: Float,
    val recoilMs: Int,
    val recoverMs: Int,
)

fun weaponStyle(weapon: Weapon): WeaponStyle = when (weapon) {
    Weapon.BOW -> WeaponStyle(shots = 1, shotSpacingMs = 0, projectileLength = 0.55f, recoil = 0.03f, squash = 0f, recoilMs = 150, recoverMs = 380)
    Weapon.BLASTER -> WeaponStyle(shots = 3, shotSpacingMs = 70, projectileLength = 0.22f, recoil = 0.05f, squash = 0.04f, recoilMs = 120, recoverMs = 460)
    Weapon.MACHINE_GUN -> WeaponStyle(shots = 5, shotSpacingMs = 45, projectileLength = 0.16f, recoil = 0.06f, squash = 0.1f, recoilMs = 110, recoverMs = 620)
}

// The weapon pokes in from the edge; it is this long relative to the pet
const val WEAPON_SIZE = 0.55f

// The pet's art leaves about 13% clear at the sides but only 8% under its paws, so the knock-back
// is capped to keep the pet inside its overlay window
fun clampPush(x: Float, y: Float, petSizePx: Float): Pair<Float, Float> =
    x.coerceIn(-0.07f * petSizePx, 0.07f * petSizePx) to y.coerceIn(-0.05f * petSizePx, 0.03f * petSizePx)

// Death plays once. Once the fatal shot is fired, nothing launched after it may show a living
// reaction before it lands; once death starts, nothing restarts or interrupts it, and later shots
// only jolt the body after it has finished. Shots are numbered in launch order.
class DeathGuard {
    private var fatalShot: Long? = null
    private var deathStartedAt: Long? = null

    val dying: Boolean get() = fatalShot != null || deathStartedAt != null

    fun fatalShotFired(shot: Long) {
        if (fatalShot == null && deathStartedAt == null) fatalShot = shot
    }

    // The reaction an impact may play, or null to leave the pet exactly as it is
    fun admit(reaction: Reaction, shot: Long, now: Long): Reaction? {
        val started = deathStartedAt
        val fatal = fatalShot
        return when {
            reaction == Reaction.DEATH -> if (started == null) {
                deathStartedAt = now
                fatalShot = null
                Reaction.DEATH
            } else null
            started != null -> if (shouldPlayReaction(Reaction.JOLT, started, now)) Reaction.JOLT else null
            fatal != null && shot > fatal -> null
            else -> reaction
        }
    }

    // The fatal shot was dropped (the pet was hidden mid-flight): treat death as already played
    fun fatalShotLost() {
        if (fatalShot != null && deathStartedAt == null) {
            fatalShot = null
            deathStartedAt = Long.MIN_VALUE / 2
        }
    }

    // A living pet is shown again (a new day or a raised limit): death is over
    fun revived() {
        fatalShot = null
        deathStartedAt = null
    }
}
