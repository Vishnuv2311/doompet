package dev.vishnuv.realitycheck.scene.living

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Where each hit's mark and each thing that stays end up. Point i depends only on (seed, i), so a new
// hit never moves the earlier ones (the same rule as decalPoints). Ported from the lab's woundAt,
// residueAt and stickPoint. Positions are fractions of the victim's square.

// zone: the damage point it gathers around, or negative when it fell back to anywhere on the body.
// rot in radians.
data class Mark(val i: Int, val zone: Int, val x: Float, val y: Float, val rot: Float, val size: Float)

// onBody: it moves with the body (stuck, anchored, stacked on top); otherwise it sits on the ground
data class Residue(val i: Int, val mode: StaysMode, val x: Float, val y: Float, val rot: Float, val size: Float, val onBody: Boolean)

// A random point on the body, preferring the middle 70% of its bounds; when that misses (an empty middle),
// any solid spot, still spread out by the random; the bounds' centre only for art with nothing solid
fun stickPoint(random: Random, body: BodyShape): Pt {
    val b = body.bounds
    repeat(STICK_TRIES) {
        val x = b.left + (0.15f + random.nextFloat() * 0.7f) * (b.right - b.left)
        val y = b.top + (0.15f + random.nextFloat() * 0.7f) * (b.bottom - b.top)
        if (body.solid(x, y)) return Pt(x, y)
    }
    val solid = body.solidPoints
    if (solid.isNotEmpty()) return solid[random.nextInt(solid.size)]
    return Pt((b.left + b.right) / 2, (b.top + b.bottom) / 2)
}

// Hit i gathers around damage point i mod n, spreading a little more as that spot fills up
fun markAt(seed: Int, i: Int, damage: DamageSpec, body: BodyShape): Mark {
    val r = Random(seed * 7919 + i * 31 + MARK_SALT)
    val rot = (r.nextFloat() - 0.5f) * 1.4f
    val size = damage.size * (0.85f + r.nextFloat() * 0.3f)
    val zones = damage.where
    if (zones.isNotEmpty()) {
        val z = i % zones.size
        val k = i / zones.size
        val a = r.nextFloat() * 2 * PI.toFloat()
        val d = (0.015f + 0.012f * minOf(k, 5)) * sqrt(r.nextFloat())
        val x = zones[z].x + cos(a) * d
        val y = zones[z].y + sin(a) * d
        if (x in 0f..1f && y in 0f..1f && body.solid(x, y)) return Mark(i, z, x, y, rot, size)
    }
    val p = stickPoint(r, body)
    return Mark(i, -1 - i, p.x, p.y, rot, size)
}

// staysArtHeight: the stays image's visible height as a fraction of its square, so stacks sit on each other
fun residueAt(seed: Int, i: Int, stays: StaysSpec, staysArtHeight: Float, damage: DamageSpec, body: BodyShape): Residue {
    val r = Random(seed * 7919 + i * 31 + RESIDUE_SALT)
    val b = body.bounds
    val size = stays.size
    val h = size * staysArtHeight * 0.94f
    return when (stays.mode) {
        StaysMode.STICK -> {
            val p = if (damage.kind != DamageKind.NONE) markAt(seed, i, damage, body).let { Pt(it.x, it.y) } else stickPoint(r, body)
            Residue(i, stays.mode, p.x, p.y, (r.nextFloat() - 0.5f) * 0.9f, size, onBody = true)
        }
        StaysMode.ANCHOR -> {
            // Fanned out from one point, like cigarettes at a mouth
            val at = stays.at ?: DEFAULT_ANCHOR
            val k = i % 9 - 4
            Residue(i, stays.mode, at.x + k * 0.006f, at.y + k * 0.012f, k * 0.1f, size, onBody = true)
        }
        // Stacked up from the top of the body. The lab also shifted each piece by its art's empty margin; that
        // is left out here, so the renderer draws stays art centred on its visible box, not its square.
        StaysMode.STACK_TOP -> Residue(
            i, stays.mode, (b.left + b.right) / 2 + (r.nextFloat() - 0.5f) * 0.06f, b.top + h * 0.08f - (i + 0.5f) * h,
            (r.nextFloat() - 0.5f) * 0.16f, size, onBody = true,
        )
        StaysMode.STACK_SIDE -> {
            // Towers of 7 in front of the victim
            val col = i / 7
            val row = i % 7
            Residue(
                i, stays.mode, SIDE_COLUMNS[col % SIDE_COLUMNS.size] + (r.nextFloat() - 0.5f) * 0.03f, b.bottom - (row + 0.5f) * h,
                (r.nextFloat() - 0.5f) * 0.1f, size, onBody = false,
            )
        }
        StaysMode.PILE -> {
            val x = 0.5f + (r.nextFloat() - 0.5f)
            val y = b.bottom - size * 0.16f - r.nextFloat() * (0.04f + 0.2f * minOf(1f, i / 14f))
            val side = if (r.nextFloat() < 0.5f) -1 else 1
            Residue(i, stays.mode, x, y, side * (PI.toFloat() / 2 + (r.nextFloat() - 0.5f) * 0.9f), size, onBody = false)
        }
        StaysMode.SCATTER -> Residue(
            i, stays.mode, 0.05f + r.nextFloat() * 1.25f, b.bottom - r.nextFloat() * 0.05f, r.nextFloat() * 2 * PI.toFloat(), size, onBody = false,
        )
        StaysMode.NONE -> Residue(i, stays.mode, 0.5f, 0.5f, 0f, size, onBody = false)
    }
}

private const val STICK_TRIES = 14
private const val MARK_SALT = 33
private const val RESIDUE_SALT = 101
private val DEFAULT_ANCHOR = Pt(0.5f, 0.6f)
private val SIDE_COLUMNS = floatArrayOf(0.74f, 0.5f, 0.94f, 0.28f)
