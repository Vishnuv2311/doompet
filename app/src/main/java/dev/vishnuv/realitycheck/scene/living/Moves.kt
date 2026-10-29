package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Transform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

// How a living victim moves alive, hurt and dead, ported from the lab's idleMove, hurtMove, deadMove and
// sputter. t in seconds, e the amplitude (0..1), frame the frame number for moves that flip every frame.
// Offsets are fractions of the target's size, rotation in degrees, all about the target's base.

private const val TAU = (2 * PI).toFloat()

private fun wave(t: Float, period: Float) = sin(TAU * t / period)

fun idleMove(move: IdleMove, t: Float, e: Float, frame: Int): Transform {
    if (e == 0f) return Transform()
    return when (move) {
        IdleMove.NONE -> Transform()
        IdleMove.VIBRATE -> { val k = if (frame % 2 == 1) 1 else -1; Transform(dy = k * 0.012f * e, rotation = k * 0.5f * e) }
        IdleMove.BREATHE -> { val s = wave(t, 2.6f); Transform(scaleX = 1 - 0.02f * s * e, scaleY = 1 + 0.045f * s * e) }
        IdleMove.BOB -> {
            // Pecks: dips forward for the first 30% of each 1.1 s
            val ph = (t % 1.1f) / 1.1f
            val down = if (ph < 0.3f) sin(PI.toFloat() * ph / 0.3f) else 0f
            Transform(dy = 0.02f * down * e, rotation = 12 * down * e)
        }
        IdleMove.FLOAT -> Transform(dy = -0.06f * wave(t, 2.8f) * e, rotation = 3 * wave(t, 3.7f) * e)
        IdleMove.TALK -> { val s = abs(wave(t, 0.7f)); Transform(scaleX = 1 - 0.012f * s * e, scaleY = 1 + 0.03f * s * e, rotation = 2.5f * wave(t, 1.6f) * e) }
        IdleMove.WAG -> Transform(rotation = 6 * wave(t, 0.55f) * e)
        IdleMove.LOOK -> { val side = if (wave(t, 3.2f) >= 0) 1 else -1; Transform(dx = 0.03f * side * e, rotation = 5 * side * e) }
        IdleMove.NOD -> { val s = max(0f, wave(t, 1.8f)); Transform(dy = 0.015f * s * e, rotation = 8 * s * e) }
    }
}

fun hurtMove(move: HurtMove, t: Float, e: Float, frame: Int): Transform {
    if (e == 0f) return Transform()
    return when (move) {
        HurtMove.NONE -> Transform()
        HurtMove.PANT -> { val s = abs(wave(t, 0.9f)); Transform(scaleX = 1 - 0.015f * s * e, scaleY = 1 - 0.03f * e + 0.04f * s * e) }
        HurtMove.WOBBLE -> Transform(dx = 0.03f * wave(t, 3.4f) * e, rotation = 8 * wave(t, 1.7f) * e)
        HurtMove.SHIVER -> { val k = if (frame % 2 == 1) 1 else -1; Transform(dx = 0.012f * k * e, rotation = 1.5f * k * e) }
        HurtMove.SAG -> {
            val s = wave(t, 3f)
            Transform(scaleX = 1 + 0.03f * e, scaleY = 1 - (0.06f + 0.025f * s) * e, rotation = (5 + 1.5f * s) * e)
        }
        HurtMove.SPUTTER -> sputter(t, e)
    }
}

// After the limit, turned about the ground point, so a body lying down rocks like a turtle
fun deadMove(move: DeadMove, t: Float, e: Float): Transform {
    if (e == 0f) return Transform()
    return when (move) {
        DeadMove.STILL -> Transform()
        DeadMove.ROCK -> { val s = wave(t, 1.4f); Transform(dx = 0.015f * s * e, rotation = 9 * s * e) }
        DeadMove.TWITCH -> {
            // Now and then (two of every three 2.3 s beats), a short jerk
            val k = floor(t / 2.3f).toInt()
            val q = (t - k * 2.3f) / 0.32f
            if (q >= 1 || Random(k).nextInt(3) == 0) Transform()
            else { val s = sin(PI.toFloat() * q); Transform(dy = -0.025f * s * e, rotation = 5 * s * e * if (k % 2 == 1) 1 else -1) }
        }
        DeadMove.FAINT -> { val s = wave(t, 3.4f); Transform(scaleX = 1 - 0.01f * s * e, scaleY = 1 + 0.025f * s * e) }
        DeadMove.SPUTTER -> sputter(t, e * 0.7f)
    }
}

// A dying engine: one cough every 1.7 s
private fun sputter(t: Float, e: Float): Transform {
    val q = (t % 1.7f) / 0.26f
    if (q >= 1) return Transform()
    val s = sin(PI.toFloat() * q)
    val side = if (floor(t / 1.7f).toInt() % 2 == 1) 1 else -1
    return Transform(dy = -0.035f * s * e, rotation = 2.5f * s * e * side, scaleY = 1 + 0.03f * s * e)
}

// Right after a hit the alive move stops, then eases back in, weaker as the damage grows
fun shock(sinceHitMs: Long, damage: Float): Float = ((sinceHitMs - 500) / 1500f).coerceIn(0f, 1f) * (1 - 0.45f * damage)

// Jolted awake: a small jump
fun startle(sinceWakeMs: Long): Transform {
    if (sinceWakeMs !in 0 until STARTLE_MS) return Transform()
    val s = sin(PI.toFloat() * sinceWakeMs / STARTLE_MS)
    return Transform(dy = -0.09f * s, scaleY = 1 + 0.05f * s)
}

// Then it looks one way and the other for whoever did it
fun lookAround(sinceWakeMs: Long): Transform {
    if (sinceWakeMs !in STARTLE_MS until LOOK_UNTIL_MS) return Transform()
    val side = if (((sinceWakeMs - STARTLE_MS) / LOOK_EVERY_MS) % 2 == 1L) -1 else 1
    return Transform(dx = 0.02f * side, rotation = 3f * side)
}

// The idle window after a reel fades out over its last 600 ms; always-on keeps it at full
fun idleAmplitude(nowMs: Long, idleUntilMs: Long, alwaysOn: Boolean): Float =
    if (alwaysOn) 1f else ((idleUntilMs - nowMs) / IDLE_FADE_MS).coerceIn(0f, 1f)

private const val STARTLE_MS = 400L
private const val LOOK_UNTIL_MS = 1800L
private const val LOOK_EVERY_MS = 350L
private const val IDLE_FADE_MS = 600f
