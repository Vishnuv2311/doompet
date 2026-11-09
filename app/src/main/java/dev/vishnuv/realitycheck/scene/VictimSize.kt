package dev.vishnuv.realitycheck.scene

// The victim's size over the reel apps, as a percent of the original 80 dp widget. Phones from before it kept a
// two-size flag (victim_big, 112 dp, which is LARGE); it is decoded here, with no migration write. The double-tap
// shortcut flips between DEFAULT and LARGE, and the home sheet's presets are SMALL, DEFAULT and LARGE.
object VictimSize {
    const val MIN = 60
    const val MAX = 160
    const val SMALL = 70
    // A little under the original 80 dp (owner's pick, 2026-11-09): 68 dp
    const val DEFAULT = 85
    const val LARGE = 140
    fun clamp(percent: Int) = percent.coerceIn(MIN, MAX)
    fun decode(percent: Int?, legacyBig: Boolean) = clamp(percent ?: if (legacyBig) LARGE else DEFAULT)
    fun dp(percent: Int) = 80f * clamp(percent) / 100f
    fun toggled(percent: Int) = if (clamp(percent) > DEFAULT) DEFAULT else LARGE
}
