package dev.vishnuv.realitycheck.scene

import kotlin.math.roundToInt

// The victim's size over the reel apps, as a percent of 68 dp, the default (owner's pick, 2026-11-09: a little
// under the original 80 dp widget, and shown as 100%). Builds from earlier that day saved a percent of 80 dp
// under another key; it is converted here to the same size. Phones from before both kept a two-size flag
// (victim_big, 112 dp, which is LARGE). Both are decoded here, with no migration write. The double-tap shortcut
// flips between DEFAULT and LARGE, and the home sheet's presets are SMALL, DEFAULT and LARGE.
object VictimSize {
    const val BASE_DP = 68f
    const val MIN = 70
    const val MAX = 190
    const val SMALL = 80
    const val DEFAULT = 100
    const val LARGE = 165
    const val STEP = 5
    fun clamp(percent: Int) = percent.coerceIn(MIN, MAX)
    fun decode(percent: Int?, oldPercent: Int?, legacyBig: Boolean) =
        clamp(percent ?: oldPercent?.let(::fromOld) ?: if (legacyBig) LARGE else DEFAULT)
    // A percent of the old 80 dp base, to the nearest step on this scale
    fun fromOld(oldPercent: Int) = clamp((oldPercent * 80f / BASE_DP / STEP).roundToInt() * STEP)
    fun dp(percent: Int) = BASE_DP * clamp(percent) / 100f
    fun toggled(percent: Int) = if (clamp(percent) > DEFAULT) DEFAULT else LARGE
}
