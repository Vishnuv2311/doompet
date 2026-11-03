package dev.vishnuv.realitycheck.ui.limits

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Where the block screen's buttons sit, measured up from the bottom edge, above the navigation bar. The
 * block screen draws the real buttons here and the editor draws ghosts of them at the same places, so what
 * is designed is what shows. Heights come from the ranges of the approved mockup: Change the limit 24 to 68,
 * Open 78 to 130, Close 140 to 196.
 */
object BlockLayout {
    /** The buttons stop this far from each side edge. */
    val ButtonSideInset: Dp = 20.dp

    val ChangeLimitBottom: Dp = 24.dp
    val ChangeLimitHeight: Dp = 44.dp

    val OpenBottom: Dp = 78.dp
    val OpenHeight: Dp = 52.dp

    val CloseBottom: Dp = 140.dp
    val CloseHeight: Dp = 56.dp

    /** The editor's check: a round button, 52 dp, 20 dp up from the bottom and 20 dp in from the trailing edge. */
    val EditorCheckSize: Dp = 52.dp
    val EditorCheckBottom: Dp = 20.dp
    val EditorCheckEnd: Dp = 20.dp

    /** The scrim behind the buttons: transparent to black at [ScrimAlpha] over the bottom [ScrimFraction] of the screen. */
    const val ScrimAlpha: Float = 0.55f
    const val ScrimFraction: Float = 0.4f
}
