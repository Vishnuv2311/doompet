package dev.vishnuv.realitycheck.scene

import kotlin.math.atan2
import kotlin.random.Random

// The stage image to show: the last image (final) from the limit on; before it the remaining images
// split [0, limit) into equal bands, so 2 images mean intact all day, then final
fun stageFor(count: Int, limit: Int, stages: Int): Int {
    val last = stages - 1
    val safeLimit = limit.coerceAtLeast(1)
    if (count >= safeLimit) return last
    return (count.toLong() * last / safeLimit).toInt().coerceIn(0, last - 1)
}

enum class VolleyAction { START, ADD_SHOT, COUNT_ONLY }

// One volley on screen at a time. Rapid scrolling adds shots to it up to a cap; past the cap (or with
// motion off) a hit is only counted, so a fast flick never builds an animation backlog. A new volley also
// waits minGapMs after the last one began: at a reel a second, volleys would run nonstop and take the CPU over
// its ceiling. A hit marked always plays regardless: the one that reaches the limit shows the death.
class VolleyPlanner(private val maxShots: Int = 3, private val minGapMs: Long = 2500) {
    private var shots = 0
    private var lastStart = Long.MIN_VALUE / 2

    fun onHit(now: Long, animate: Boolean = true, always: Boolean = false): VolleyAction = when {
        !animate -> VolleyAction.COUNT_ONLY
        shots == 0 && (always || now - lastStart >= minGapMs) -> VolleyAction.START.also {
            shots = 1
            lastStart = now
        }
        shots in 1 until maxShots -> VolleyAction.ADD_SHOT.also { shots++ }
        else -> VolleyAction.COUNT_ONLY
    }

    fun onVolleyEnd() {
        shots = 0
    }
}

// Thrown path: straight across in x, a parabola in y that rises apex units above the straight line
data class Arc(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float, val apex: Float) {
    fun x(t: Float): Float = fromX + (toX - fromX) * t
    fun y(t: Float): Float = fromY + (toY - fromY) * t - 4f * apex * t * (1f - t)

    // Direction of travel in degrees (0 = right, y down), for projectiles that point where they fly
    fun angle(t: Float): Float {
        val dx = toX - fromX
        val dy = (toY - fromY) - 4f * apex * (1f - 2f * t)
        return Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    }
}

// The built-in pets' Lottie markers: idle_0..idle_4 lose health, dead from the limit on. While a shot is
// incoming an upright pet (up to idle_2) panics; from idle_3 it lies hurt, and springing up to panic
// would look like it recovered for every shot, so it stays down.
fun petPose(count: Int, limit: Int, incoming: Boolean): String {
    val stage = stageFor(count, limit, PET_STAGES)
    return when {
        stage == PET_STAGES - 1 -> "dead"
        incoming && stage <= LAST_UPRIGHT_STAGE -> "afraid"
        else -> "idle_$stage"
    }
}

private const val PET_STAGES = 6
private const val LAST_UPRIGHT_STAGE = 2

// Fractions of the target image
data class Region(val left: Float, val top: Float, val right: Float, val bottom: Float)

const val MAX_DECALS = 24

// Point i depends only on (seed, i): a new hit adds a decal without moving the earlier ones
fun decalPoints(seed: Int, count: Int, region: Region): List<Pair<Float, Float>> =
    (0 until count.coerceIn(0, MAX_DECALS)).map { i ->
        val r = Random(seed * 31 + i)
        (region.left + r.nextFloat() * (region.right - region.left)) to
            (region.top + r.nextFloat() * (region.bottom - region.top))
    }

// Where a point of the hit region meets the art: the first solid pixel at or below it in its column. The
// region is drawn on the intact image, so a shot aimed where a fallen tower stood lands on the rubble rather
// than in the air. With nothing solid below, the point stays. column(x, fromY) returns the ARGB pixels of
// column x from row fromY to the bottom.
fun landOn(fx: Float, fy: Float, width: Int, height: Int, column: (x: Int, fromY: Int) -> IntArray): Pair<Float, Float> {
    val x = (fx * width).toInt().coerceIn(0, width - 1)
    val fromY = (fy * height).toInt().coerceIn(0, height - 1)
    val solid = column(x, fromY).indexOfFirst { it ushr 24 >= SOLID_ALPHA }
    if (solid <= 0) return fx to fy
    return fx to (fromY + solid + 0.5f) / height
}

private const val SOLID_ALPHA = 128

// thermal is a PowerManager.THERMAL_STATUS_* value
data class PowerState(val screenOn: Boolean, val powerSave: Boolean, val thermal: Int)

// How much a scene may move right now. FEWEST: battery saver; frame scenes play their fewest frames, the
// built-in scenes don't move.
enum class Motion { FULL, FEWEST, OFF }

// Motion only when the phone can afford it. After running hot, motion stays off for a cooldown so it
// doesn't flip on and off around the threshold.
class MotionPolicy(private val cooldownMs: Long = 60_000) {
    private var lastHot: Long? = null

    fun motion(state: PowerState, now: Long): Motion {
        if (state.thermal >= THERMAL_MODERATE) {
            lastHot = now
            return Motion.OFF
        }
        if (!state.screenOn) return Motion.OFF
        lastHot?.let { if (now - it < cooldownMs) return Motion.OFF }
        return if (state.powerSave) Motion.FEWEST else Motion.FULL
    }

    private companion object {
        const val THERMAL_MODERATE = 2
    }
}
