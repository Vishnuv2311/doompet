package dev.vishnuv.realitycheck.scene

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// What a scene does on its own between hits: creatures breathe, bob and hop; objects rock and shudder
enum class LifePreset { CREATURE, OBJECT, STILL }

enum class Move(val durationMs: Long) {
    BREATHE(900), BOB(600), HOP(560), WIGGLE(700), LEAN(800), ROCK(800), SHUDDER(450), SETTLE(600),
    // Swaps in the stage's extra frame (eyes closed, flag flipped) for a moment
    BLINK(260),
}

// What a scene does when something happens to it
enum class Reaction(val durationMs: Long) { IMPACT(380), STAGE_CHANGE(560), COLLAPSE(760) }

class Moment(val move: Move, val durationMs: Long = move.durationMs)

// Offsets are fractions of the target's size, rotation in degrees, all about the target's base.
// alt shows the stage's extra frame instead of its image.
data class Transform(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rotation: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val alt: Boolean = false,
) {
    operator fun plus(o: Transform) = Transform(
        dx = dx + o.dx,
        dy = dy + o.dy,
        rotation = rotation + o.rotation,
        scaleX = scaleX * o.scaleX,
        scaleY = scaleY * o.scaleY,
        alt = alt || o.alt,
    )
}

// Life comes in short moments with long pauses: the scene moves about a tenth of the time and draws
// nothing in between. Health drains the energy: pauses lengthen and the playful moves stop.
class LifeScheduler(private val preset: LifePreset, private val random: Random = Random.Default) {
    // health: 0 untouched .. 1 at the limit
    fun nextDelayMs(health: Float): Long {
        val h = health.coerceIn(0f, 1f)
        // Every drawn frame costs about 9 ms of CPU across threads (Pixel 8), so moments stay rare
        val lo = 4_500 + 6_000 * h
        val hi = 9_000 + 6_000 * h
        return (lo + random.nextFloat() * (hi - lo)).toLong()
    }

    fun nextMoment(health: Float, final: Boolean, hasAlt: Boolean): Moment? {
        if (preset == LifePreset.STILL || final) return null
        val lively = health < LIVELY_UNTIL
        val pool = when (preset) {
            LifePreset.CREATURE ->
                if (lively) listOf(Move.BREATHE, Move.BREATHE, Move.BOB, Move.HOP, Move.WIGGLE, Move.LEAN)
                else listOf(Move.BREATHE, Move.BREATHE, Move.LEAN, Move.BOB)
            else ->
                if (lively) listOf(Move.ROCK, Move.ROCK, Move.SHUDDER, Move.SETTLE, Move.BOB)
                else listOf(Move.SHUDDER, Move.SETTLE, Move.ROCK)
        }
        val blinks = if (!hasAlt) 0 else if (preset == LifePreset.CREATURE) 3 else 2
        val moves = pool + List(blinks) { Move.BLINK }
        return Moment(moves[random.nextInt(moves.size)])
    }

    private companion object {
        const val LIVELY_UNTIL = 0.5f
    }
}

// t runs 0..1 over the move; energy 1 (fresh) .. about 0.4 (badly hurt) scales how big it is
fun moveTransform(move: Move, t: Float, energy: Float): Transform {
    val e = energy.coerceIn(0f, 1f)
    val env = sin(PI * t).toFloat()
    fun wave(cycles: Float) = sin(PI * cycles * t).toFloat()
    return when (move) {
        Move.BREATHE -> Transform(scaleX = 1 - 0.02f * e * env, scaleY = 1 + 0.04f * e * env)
        Move.BOB -> Transform(dy = -0.03f * e * env)
        Move.HOP -> Transform(dy = -0.08f * e * env, scaleX = 1 - 0.02f * e * env, scaleY = 1 + 0.04f * e * env)
        Move.WIGGLE -> Transform(rotation = 6f * e * wave(5f) * env)
        Move.LEAN -> Transform(rotation = 5f * e * env)
        Move.ROCK -> Transform(rotation = 3f * e * wave(3f) * env)
        Move.SHUDDER -> Transform(dx = 0.012f * e * wave(9f) * env)
        Move.SETTLE -> Transform(scaleX = 1 + 0.015f * e * env, scaleY = 1 - 0.03f * e * env)
        Move.BLINK -> Transform(alt = t in 0.15f..0.85f)
    }
}

// Null once the reaction has played out
fun reactionTransform(reaction: Reaction, elapsedMs: Long): Transform? {
    if (elapsedMs > reaction.durationMs) return null
    val p = (elapsedMs.toFloat() / reaction.durationMs).coerceIn(0f, 1f)
    val fade = 1 - p
    val env = sin(PI * p).toFloat()
    fun wave(cycles: Float) = sin(PI * cycles * p).toFloat()
    return when (reaction) {
        // Squashed by the hit, a short shake
        Reaction.IMPACT -> Transform(
            dx = 0.02f * wave(6f) * fade,
            scaleX = 1 + 0.06f * env * fade,
            scaleY = 1 - 0.12f * env * fade,
        )
        // Shaken hard while it turns into the next stage
        Reaction.STAGE_CHANGE -> Transform(
            dx = 0.03f * wave(8f) * fade,
            rotation = 4f * wave(6f) * fade,
            scaleY = 1 + 0.05f * env,
        )
        // Sinks and flattens into its final state
        Reaction.COLLAPSE -> Transform(
            dx = 0.015f * wave(10f) * fade,
            dy = 0.04f * env,
            scaleX = 1 + 0.08f * env,
            scaleY = 1 - 0.18f * env,
        )
    }
}

// Braced for an incoming shot (it comes from the right): leans away and crouches. progress 0..1
fun braceTransform(progress: Float): Transform {
    val p = progress.coerceIn(0f, 1f)
    if (p == 0f) return Transform()
    return Transform(dx = -0.01f * p, rotation = -6f * p, scaleX = 1 + 0.03f * p, scaleY = 1 - 0.06f * p)
}

// Everything moving a target right now: bracing for a shot, a reaction, a life moment. Times are in
// milliseconds on one clock. A hit cuts a life moment short.
class TargetMotion {
    private var braceFrom = 0f
    private var braceTo = 0f
    private var braceAt = 0L
    private var reaction: Reaction? = null
    private var reactionAt = 0L
    private var moment: Moment? = null
    private var momentAt = 0L
    private var energy = 1f

    fun brace(on: Boolean, now: Long) {
        val target = if (on) 1f else 0f
        if (target == braceTo) return
        braceFrom = braceProgress(now)
        braceTo = target
        braceAt = now
    }

    fun react(reaction: Reaction, now: Long) {
        this.reaction = reaction
        reactionAt = now
        moment = null
    }

    fun play(moment: Moment, energy: Float, now: Long) {
        if (reactionActive(now)) return
        this.moment = moment
        this.energy = energy
        momentAt = now
    }

    fun transform(now: Long): Transform {
        var t = braceTransform(braceProgress(now))
        reaction?.let { r -> reactionTransform(r, now - reactionAt)?.let { t += it } }
        moment?.takeIf { now - momentAt <= it.durationMs }?.let {
            t += moveTransform(it.move, (now - momentAt).toFloat() / it.durationMs, energy)
        }
        return t
    }

    fun moving(now: Long): Boolean =
        braceProgress(now) != braceTo || reactionActive(now) || moment?.let { now - momentAt <= it.durationMs } == true

    // A reaction or a brace change is playing: these want the full frame rate, life moments don't
    fun reacting(now: Long): Boolean = reactionActive(now) || braceProgress(now) != braceTo

    private fun reactionActive(now: Long) = reaction?.let { now - reactionAt <= it.durationMs } == true

    private fun braceProgress(now: Long): Float {
        val duration = if (braceTo > braceFrom) BRACE_IN_MS else BRACE_OUT_MS
        val p = ((now - braceAt).toFloat() / duration).coerceIn(0f, 1f)
        return braceFrom + (braceTo - braceFrom) * p
    }

    private companion object {
        const val BRACE_IN_MS = 140f
        const val BRACE_OUT_MS = 220f
    }
}
