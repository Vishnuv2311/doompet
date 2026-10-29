package dev.vishnuv.realitycheck.scene.living

import kotlin.math.sin

// What a particle is drawn with; the view keeps one small bitmap per sprite
enum class Sprite { DUST, SPARK, STAR, SWEAT, FEATHER, Z, BANG, SMOKE_LIGHT, SMOKE_GREY, SMOKE_BLACK, FLAME, FLAG, TOMBSTONE, TEAR, SKULL, BOLT }

// Zzz, dust, feathers, smoke and the like, ported from the lab's sim.parts. Storage is parallel arrays
// allocated once, so a frame allocates nothing; a spawn past capacity replaces the oldest. Positions are
// screen px, velocities px per second, gravity px per second², rotations degrees and degrees per second.
class Particles(private val capacity: Int = 48) {
    private val sprites = arrayOfNulls<Sprite>(capacity)
    private val xs = FloatArray(capacity)
    private val ys = FloatArray(capacity)
    private val vxs = FloatArray(capacity)
    private val vys = FloatArray(capacity)
    private val gs = FloatArray(capacity)
    private val ages = LongArray(capacity)
    private val lives = LongArray(capacity)
    private val s0s = FloatArray(capacity)
    private val s1s = FloatArray(capacity)
    private val rots = FloatArray(capacity)
    private val spins = FloatArray(capacity)
    private val a0s = FloatArray(capacity)
    private val sways = FloatArray(capacity)
    private val phases = FloatArray(capacity)
    private val fadeIns = BooleanArray(capacity)

    var count = 0
        private set

    // fadeIn: the lab's ambient particles (smoke, Zzz, drops) fade in over FADE_IN_MS. sway: px per second of
    // side-to-side drift; phase: where in the sway it starts.
    fun spawn(
        sprite: Sprite, x: Float, y: Float, vx: Float, vy: Float, gravity: Float, lifeMs: Long, size0: Float, size1: Float,
        rot: Float = 0f, spin: Float = 0f, alpha0: Float = 1f, sway: Float = 0f, phase: Float = 0f, fadeIn: Boolean = false,
    ) {
        if (count == capacity) remove(oldest())
        val i = count++
        sprites[i] = sprite; xs[i] = x; ys[i] = y; vxs[i] = vx; vys[i] = vy; gs[i] = gravity
        ages[i] = 0; lives[i] = lifeMs.coerceAtLeast(1); s0s[i] = size0; s1s[i] = size1
        rots[i] = rot; spins[i] = spin; a0s[i] = alpha0; sways[i] = sway; phases[i] = phase; fadeIns[i] = fadeIn
    }

    fun step(dtMs: Long) {
        val dt = dtMs / 1000f
        var i = 0
        while (i < count) {
            ages[i] += dtMs
            if (ages[i] >= lives[i]) { remove(i); continue }
            xs[i] += vxs[i] * dt + if (sways[i] != 0f) sin(ages[i] / SWAY_MS + phases[i]) * sways[i] * dt else 0f
            // Exact under constant gravity, so a long gap between frames lands where small steps would
            ys[i] += vys[i] * dt + 0.5f * gs[i] * dt * dt
            vys[i] += gs[i] * dt
            rots[i] += spins[i] * dt
            i++
        }
    }

    fun clear(sprite: Sprite? = null) {
        if (sprite == null) { count = 0; return }
        var i = 0
        while (i < count) if (sprites[i] == sprite) remove(i) else i++
    }

    // Any burst (not ambient) particle still flying: the scene is reacting, so it draws faster
    val hasBursts: Boolean get() {
        for (i in 0 until count) if (!fadeIns[i]) return true
        return false
    }

    fun sprite(i: Int): Sprite = sprites[i]!!
    fun x(i: Int): Float = xs[i]
    fun y(i: Int): Float = ys[i]
    fun size(i: Int): Float = lerp(s0s[i], s1s[i], progress(i))
    fun rot(i: Int): Float = rots[i]
    fun alpha(i: Int): Float = a0s[i] * (if (fadeIns[i]) minOf(1f, ages[i] / FADE_IN_MS) else 1f) * (1 - progress(i))

    private fun progress(i: Int): Float = ages[i].toFloat() / lives[i]

    private fun oldest(): Int {
        var o = 0
        for (i in 1 until count) if (ages[i] > ages[o]) o = i
        return o
    }

    // Keeps the order (drawing order is spawn order): shifts the later ones down
    private fun remove(i: Int) {
        for (j in i until count - 1) {
            sprites[j] = sprites[j + 1]; xs[j] = xs[j + 1]; ys[j] = ys[j + 1]; vxs[j] = vxs[j + 1]; vys[j] = vys[j + 1]
            gs[j] = gs[j + 1]; ages[j] = ages[j + 1]; lives[j] = lives[j + 1]; s0s[j] = s0s[j + 1]; s1s[j] = s1s[j + 1]
            rots[j] = rots[j + 1]; spins[j] = spins[j + 1]; a0s[j] = a0s[j + 1]; sways[j] = sways[j + 1]
            phases[j] = phases[j + 1]; fadeIns[j] = fadeIns[j + 1]
        }
        count--
    }

    private companion object {
        const val FADE_IN_MS = 200f
        const val SWAY_MS = 260f
    }
}
