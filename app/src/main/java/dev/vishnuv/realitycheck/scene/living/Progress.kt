package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.MAX_DECALS

// How far through the day the victim is. Everything that grows (marks, swelling, the hurt look) follows
// count / limit, so one glance tells how close the limit is, whatever the limit.

fun damageFraction(count: Int, limit: Int): Float = (count.toFloat() / limit.coerceAtLeast(1)).coerceIn(0f, 1f)

fun atLimit(count: Int, limit: Int): Boolean = count >= limit.coerceAtLeast(1)

// Marks shown at this count: one per reel up to the cap; for bigger limits the cap is spread over the
// day, so the last mark arrives at the limit whatever the limit, and never more than one per reel
fun markCount(count: Int, limit: Int): Int {
    val safeLimit = limit.coerceAtLeast(1)
    val reels = count.coerceIn(0, safeLimit)
    if (safeLimit <= MAX_DECALS) return reels
    return (reels.toLong() * MAX_DECALS / safeLimit).toInt()
}

// The hurt move fades in over a short band around hurt.from (the lab's hurtWeight)
fun hurtWeight(damage: Float, from: Float): Float = ((damage - from + 0.05f) / 0.15f).coerceIn(0f, 1f)

// The hurt image replaces the start image from hurt.from until the final image takes over
fun showsHurtLook(count: Int, limit: Int, from: Float): Boolean = !atLimit(count, limit) && damageFraction(count, limit) >= from
