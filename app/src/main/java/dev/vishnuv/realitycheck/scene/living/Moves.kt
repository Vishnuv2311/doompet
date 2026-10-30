package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Transform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

// How a living victim moves alive, hurt and dead, ported from the lab's idleMove, hurtMove, deadMove and
// sputter. t in seconds, e the amplitude (0..1), frame the frame number for moves that flip every frame.
// Offsets are fractions of the target's size, rotation in degrees, all about the target's base.

private const val TAU = (2 * PI).toFloat()

private fun wave(t: Float, period: Float) = sin(TAU * t / period)

// A move's offset, written into one reused object so a frame allocates nothing; the same fields as Transform
class Motion {
    var dx = 0f; var dy = 0f; var rotation = 0f; var scaleX = 1f; var scaleY = 1f

    fun reset(): Motion = set()

    fun set(dx: Float = 0f, dy: Float = 0f, rotation: Float = 0f, scaleX: Float = 1f, scaleY: Float = 1f): Motion {
        this.dx = dx; this.dy = dy; this.rotation = rotation; this.scaleX = scaleX; this.scaleY = scaleY
        return this
    }

    fun toTransform() = Transform(dx, dy, rotation, scaleX, scaleY)
}

// Which beats twitch: a steady pick per beat, without a Random per frame
private fun beat(k: Int): Int {
    var h = k * -0x61c88647
    h = h xor (h ushr 15)
    return (h and 0x7fffffff) % 1000
}

fun idleMove(move: IdleMove, t: Float, e: Float, frame: Int, out: Motion): Motion {
    if (e == 0f) return out.reset()
    return when (move) {
        IdleMove.NONE -> out.reset()
        IdleMove.VIBRATE -> { val k = if (frame % 2 == 1) 1 else -1; out.set(dy = k * 0.012f * e, rotation = k * 0.5f * e) }
        IdleMove.BREATHE -> { val s = wave(t, 2.6f); out.set(scaleX = 1 - 0.02f * s * e, scaleY = 1 + 0.045f * s * e) }
        IdleMove.BOB -> {
            // Pecks: dips forward for the first 30% of each 1.1 s
            val ph = (t % 1.1f) / 1.1f
            val down = if (ph < 0.3f) sin(PI.toFloat() * ph / 0.3f) else 0f
            out.set(dy = 0.02f * down * e, rotation = 12 * down * e)
        }
        IdleMove.FLOAT -> out.set(dy = -0.06f * wave(t, 2.8f) * e, rotation = 3 * wave(t, 3.7f) * e)
        IdleMove.TALK -> { val s = abs(wave(t, 0.7f)); out.set(scaleX = 1 - 0.012f * s * e, scaleY = 1 + 0.03f * s * e, rotation = 2.5f * wave(t, 1.6f) * e) }
        IdleMove.WAG -> out.set(rotation = 6 * wave(t, 0.55f) * e)
        IdleMove.LOOK -> { val side = if (wave(t, 3.2f) >= 0) 1 else -1; out.set(dx = 0.03f * side * e, rotation = 5 * side * e) }
        IdleMove.NOD -> { val s = max(0f, wave(t, 1.8f)); out.set(dy = 0.015f * s * e, rotation = 8 * s * e) }
    }
}

fun hurtMove(move: HurtMove, t: Float, e: Float, frame: Int, out: Motion): Motion {
    if (e == 0f) return out.reset()
    return when (move) {
        HurtMove.NONE -> out.reset()
        HurtMove.PANT -> { val s = abs(wave(t, 0.9f)); out.set(scaleX = 1 - 0.015f * s * e, scaleY = 1 - 0.03f * e + 0.04f * s * e) }
        HurtMove.WOBBLE -> out.set(dx = 0.03f * wave(t, 3.4f) * e, rotation = 8 * wave(t, 1.7f) * e)
        HurtMove.SHIVER -> { val k = if (frame % 2 == 1) 1 else -1; out.set(dx = 0.012f * k * e, rotation = 1.5f * k * e) }
        HurtMove.SAG -> {
            val s = wave(t, 3f)
            out.set(scaleX = 1 + 0.03f * e, scaleY = 1 - (0.06f + 0.025f * s) * e, rotation = (5 + 1.5f * s) * e)
        }
        HurtMove.SPUTTER -> sputter(t, e, out)
    }
}

// After the limit, turned about the ground point, so a body lying down rocks like a turtle
fun deadMove(move: DeadMove, t: Float, e: Float, out: Motion): Motion {
    if (e == 0f) return out.reset()
    return when (move) {
        DeadMove.STILL -> out.reset()
        DeadMove.ROCK -> { val s = wave(t, 1.4f); out.set(dx = 0.015f * s * e, rotation = 9 * s * e) }
        DeadMove.TWITCH -> {
            // Now and then (two of every three 2.3 s beats), a short jerk
            val k = floor(t / 2.3f).toInt()
            val q = (t - k * 2.3f) / 0.32f
            if (q >= 1 || beat(k) % 3 == 0) out.reset()
            else { val s = sin(PI.toFloat() * q); out.set(dy = -0.025f * s * e, rotation = 5 * s * e * if (k % 2 == 1) 1 else -1) }
        }
        DeadMove.FAINT -> { val s = wave(t, 3.4f); out.set(scaleX = 1 - 0.01f * s * e, scaleY = 1 + 0.025f * s * e) }
        DeadMove.SPUTTER -> sputter(t, e * 0.7f, out)
    }
}

// A dying engine: one cough every 1.7 s
private fun sputter(t: Float, e: Float, out: Motion): Motion {
    val q = (t % 1.7f) / 0.26f
    if (q >= 1) return out.reset()
    val s = sin(PI.toFloat() * q)
    val side = if (floor(t / 1.7f).toInt() % 2 == 1) 1 else -1
    return out.set(dy = -0.035f * s * e, rotation = 2.5f * s * e * side, scaleY = 1 + 0.03f * s * e)
}

// Right after a hit the alive move stops, then eases back in, weaker as the damage grows
fun shock(sinceHitMs: Long, damage: Float): Float = ((sinceHitMs - 500) / 1500f).coerceIn(0f, 1f) * (1 - 0.45f * damage)

// Jolted awake: a small jump
fun startle(sinceWakeMs: Long, out: Motion): Motion {
    if (sinceWakeMs !in 0 until STARTLE_MS) return out.reset()
    val s = sin(PI.toFloat() * sinceWakeMs / STARTLE_MS)
    return out.set(dy = -0.09f * s, scaleY = 1 + 0.05f * s)
}

// Then it looks one way and the other for whoever did it
fun lookAround(sinceWakeMs: Long, out: Motion): Motion {
    if (sinceWakeMs !in STARTLE_MS until LOOK_UNTIL_MS) return out.reset()
    val side = if (((sinceWakeMs - STARTLE_MS) / LOOK_EVERY_MS) % 2 == 1L) -1 else 1
    return out.set(dx = 0.02f * side, rotation = 3f * side)
}

// The same moves as values, for tests and one-off use
fun idleMove(move: IdleMove, t: Float, e: Float, frame: Int): Transform = idleMove(move, t, e, frame, Motion()).toTransform()
fun hurtMove(move: HurtMove, t: Float, e: Float, frame: Int): Transform = hurtMove(move, t, e, frame, Motion()).toTransform()
fun deadMove(move: DeadMove, t: Float, e: Float): Transform = deadMove(move, t, e, Motion()).toTransform()
fun startle(sinceWakeMs: Long): Transform = startle(sinceWakeMs, Motion()).toTransform()
fun lookAround(sinceWakeMs: Long): Transform = lookAround(sinceWakeMs, Motion()).toTransform()

// The idle window after a reel fades out over its last 600 ms; always-on keeps it at full
fun idleAmplitude(nowMs: Long, idleUntilMs: Long, alwaysOn: Boolean): Float =
    if (alwaysOn) 1f else ((idleUntilMs - nowMs) / IDLE_FADE_MS).coerceIn(0f, 1f)

private const val STARTLE_MS = 400L
private const val LOOK_UNTIL_MS = 1800L
private const val LOOK_EVERY_MS = 350L
private const val IDLE_FADE_MS = 600f
