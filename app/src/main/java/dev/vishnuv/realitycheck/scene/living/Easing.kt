package dev.vishnuv.realitycheck.scene.living

import kotlin.math.pow

// The lab's easing curves, t in 0..1

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun easeIn(t: Float) = t * t

internal fun easeOut(t: Float) = 1 - (1 - t).pow(3)

internal fun easeInOut(t: Float) = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

// Overshoots a little, then settles
internal fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1
    return 1 + c3 * (t - 1).pow(3) + c1 * (t - 1).pow(2)
}

internal fun bounceOut(t: Float): Float {
    val n = 7.5625f
    val d = 2.75f
    return when {
        t < 1 / d -> n * t * t
        t < 2 / d -> { val u = t - 1.5f / d; n * u * u + 0.75f }
        t < 2.5f / d -> { val u = t - 2.25f / d; n * u * u + 0.9375f }
        else -> { val u = t - 2.625f / d; n * u * u + 0.984375f }
    }
}
