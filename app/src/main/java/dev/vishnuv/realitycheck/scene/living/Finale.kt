package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Region
import kotlin.math.PI
import kotlin.math.sin

// How the victim gets to its end at the limit, ported from the lab's finalPose and slump. The final image
// takes over FINALE_SWAP_AT of the way through.

const val FINALE_DELAY_MS = 180L
const val FINALE_SWAP_AT = 0.4f

fun finaleMs(kind: Ending): Long = when (kind) {
    Ending.COLLAPSE -> 800
    Ending.FLIP -> 700
    Ending.TIP_OVER -> 650
    Ending.SLUMP -> 900
    Ending.FLATTEN -> 1000
    Ending.POP -> 600
    Ending.BURY -> 300
}

// rotation turns about the body's centre, baseRotation about its ground point (degrees); dy in fractions
// of the target's size
data class FinalePose(
    var scaleX: Float = 1f,
    var scaleY: Float = 1f,
    var rotation: Float = 0f,
    var dy: Float = 0f,
    var baseRotation: Float = 0f,
) {
    fun set(scaleX: Float = 1f, scaleY: Float = 1f, rotation: Float = 0f, dy: Float = 0f, baseRotation: Float = 0f): FinalePose {
        this.scaleX = scaleX; this.scaleY = scaleY; this.rotation = rotation; this.dy = dy; this.baseRotation = baseRotation
        return this
    }
}

// progress: 0..1 through the finale. madeFinalImage: an AI final image shows the end pose itself, so the body
// only gives way before it takes over. aspect: width over height at the end of the day (endAspect).
// side: the side the last shot came from (-1 left, 1 right); it falls away from it.
fun finalePose(kind: Ending, progress: Float, madeFinalImage: Boolean, aspect: Float, side: Int, bounds: Region): FinalePose =
    finalePose(kind, progress, madeFinalImage, aspect, side, bounds, FinalePose())

// The same, written into out so a frame allocates nothing
fun finalePose(kind: Ending, progress: Float, madeFinalImage: Boolean, aspect: Float, side: Int, bounds: Region, out: FinalePose): FinalePose {
    // A long gap between frames, or a victim already dead at start, must not run the curves past the end
    val p = progress.coerceIn(0f, 1f)
    val lying = aspect >= LYING_ASPECT
    val effective = if (madeFinalImage && kind !in OWN_MOTION) Ending.COLLAPSE else kind
    return when (effective) {
        Ending.COLLAPSE -> if (p < 0.45f) {
            val q = easeIn(p / 0.45f)
            out.set(scaleX = 1 + 0.12f * q, scaleY = 1 - 0.3f * q)
        } else {
            val q = easeOutBack((p - 0.45f) / 0.55f)
            out.set(scaleX = lerp(1.12f, if (madeFinalImage) 1f else 1.08f, q), scaleY = lerp(0.7f, if (madeFinalImage) 1f else 0.8f, q))
        }
        Ending.FLIP -> out.set(rotation = 180 * easeInOut(p), dy = -0.3f * sin(PI.toFloat() * p))
        Ending.TIP_OVER -> if (lying) slump(p, LEAN_LYING, side, out) else {
            // Turned 90 degrees about its centre, then lowered so its side rests on the ground
            val q = bounceOut(p)
            val rest = bounds.bottom - (bounds.top + bounds.bottom) / 2 - (bounds.right - bounds.left) / 2
            out.set(rotation = 90f * -side * q, dy = rest * q)
        }
        Ending.SLUMP -> slump(p, if (lying) LEAN_LYING else LEAN_UPRIGHT, side, out)
        Ending.FLATTEN -> { val q = easeOut(p); out.set(scaleX = lerp(1f, 1.45f, q), scaleY = lerp(1f, 0.3f, q)) }
        Ending.POP -> if (p < 0.5f) {
            val s = 1 + 0.2f * easeIn(p / 0.5f)
            out.set(scaleX = s, scaleY = s)
        } else {
            val s = lerp(1.2f, 1f, easeOutBack((p - 0.5f) / 0.5f))
            out.set(scaleX = s, scaleY = s)
        }
        Ending.BURY -> out.set()
    }
}

// Knees give first, then it leans over and stays there, pivoting on the ground; lying down it only goes limp
private fun slump(p: Float, lean: Float, side: Int, out: FinalePose): FinalePose {
    val k = easeIn((p / 0.35f).coerceIn(0f, 1f))
    val q = bounceOut(((p - 0.25f) / 0.75f).coerceIn(0f, 1f))
    return out.set(scaleX = 1 + 0.04f * k + 0.06f * q, scaleY = 1 - 0.1f * k - 0.16f * q, baseRotation = lean * -side * q)
}

// Endings that move the same with or without a final image
private val OWN_MOTION = setOf(Ending.POP, Ending.BURY, Ending.COLLAPSE)
private const val LEAN_LYING = 6f
private const val LEAN_UPRIGHT = 22f
