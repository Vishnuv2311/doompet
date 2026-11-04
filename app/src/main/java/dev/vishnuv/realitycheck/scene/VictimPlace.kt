package dev.vishnuv.realitycheck.scene

import kotlin.math.max
import kotlin.math.roundToInt

// The victim's top as a fraction of the screen height until the user moves it: clear of the reel apps' buttons
const val DEFAULT_VICTIM_Y = 0.52f
const val VICTIM_BIG_DP = 112
const val VICTIM_TOP_CLEAR_DP = 48
// The reel apps' bottom navigation plus the gesture bar
const val VICTIM_BOTTOM_CLEAR_DP = 88
// The count's window under the widget, in widget heights: just room for its capsule at the bump's peak. It starts
// a little above the widget's bottom, because art rarely reaches the very edge of its square.
const val COUNT_HEIGHT = 0.28f
const val COUNT_OVERLAP = 0.08f
const val SNAP_MS = 150L

enum class VictimSide { LEFT, RIGHT }

// Where the user left the victim. The height is a fraction, so another display size keeps the same place.
data class VictimSpot(val side: VictimSide = VictimSide.LEFT, val y: Float = DEFAULT_VICTIM_Y) {
    companion object {
        fun decode(side: String?, y: Float?) = VictimSpot(
            VictimSide.entries.firstOrNull { it.name == side } ?: VictimSide.LEFT,
            y?.takeUnless(Float::isNaN)?.coerceIn(0f, 1f) ?: DEFAULT_VICTIM_Y,
        )
    }
}

data class SpotPx(val x: Int, val y: Int)

// Where the widget's top-left may go, in screen px, keeping it and the count under it on screen. rightReachPx: how
// far the scene draws right of the widget's left edge; on the right side all of that stays on screen.
class VictimBounds(
    private val screenW: Int,
    private val screenH: Int,
    private val widgetPx: Int,
    countPx: Int,
    marginPx: Int,
    topPx: Int,
    bottomPx: Int,
    rightReachPx: Int = widgetPx,
) {
    private val minX = marginPx
    private val maxX = max(minX, screenW - rightReachPx - marginPx)
    private val minY = topPx
    private val maxY = max(minY, screenH - bottomPx - countPx - widgetPx)

    fun px(spot: VictimSpot) = SpotPx(
        if (spot.side == VictimSide.LEFT) minX else maxX,
        (spot.y * screenH).toInt().coerceIn(minY, maxY),
    )

    fun clamp(x: Float, y: Float) = SpotPx(x.toInt().coerceIn(minX, maxX), y.toInt().coerceIn(minY, maxY))

    // Letting go: the nearer side by the widget's centre, and the height it was dropped at
    fun drop(x: Int, y: Int) = VictimSpot(
        if (x + widgetPx / 2f < screenW / 2f) VictimSide.LEFT else VictimSide.RIGHT,
        y.toFloat() / screenH,
    )
}

// The slide to the side after a drop, easing out
fun snapX(from: Int, to: Int, elapsedMs: Long): Int {
    val t = (elapsedMs.toFloat() / SNAP_MS).coerceIn(0f, 1f)
    return from + ((to - from) * (1 - (1 - t) * (1 - t))).roundToInt()
}

// A built-in scene's shot starts just off the side of the screen farther from the victim
fun throwFromX(targetCenterX: Float, screenW: Float, projectileW: Float): Float =
    if (targetCenterX < screenW / 2) screenW + projectileW else -projectileW
