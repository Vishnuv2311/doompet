package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The colour bar, top to bottom: white to black through the greys, then the hues (the mockup's STOPS). */
internal val SLIDER_STOPS: List<Int> = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFFF1744, 0xFFFF9100, 0xFFFFEA00, 0xFF00E676,
    0xFF00E5FF, 0xFF2979FF, 0xFF651FFF, 0xFFD500F9, 0xFFFF4081,
).map { it.toInt() }

/** The colour at [t] (0 top, 1 bottom), blended channel by channel between the two stops around it. */
internal fun colourAt(t: Float): Int {
    val n = SLIDER_STOPS.size - 1
    val p = (t.coerceIn(0f, 1f) * n)
    val i = p.toInt().coerceAtMost(n - 1)
    val f = p - i
    val a = SLIDER_STOPS[i]
    val b = SLIDER_STOPS[i + 1]
    fun ch(shift: Int): Int {
        val x = (a shr shift) and 0xFF
        val y = (b shr shift) and 0xFF
        return (x + (y - x) * f).roundToInt() and 0xFF
    }
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * Where on the bar [argb] sits: the nearest of a thousand steps. A text's colour came from the bar (or is
 * white), so reopening it puts the thumb back where it was instead of at the top.
 */
internal fun fractionFor(argb: Int): Float {
    var best = 0f
    var bestD = Int.MAX_VALUE
    for (i in 0..STEPS) {
        val t = i / STEPS.toFloat()
        val c = colourAt(t)
        val d = sq(((c shr 16) and 0xFF) - ((argb shr 16) and 0xFF)) + sq(((c shr 8) and 0xFF) - ((argb shr 8) and 0xFF)) + sq((c and 0xFF) - (argb and 0xFF))
        if (d < bestD) {
            bestD = d
            best = t
            if (d == 0) break
        }
    }
    return best
}

private const val STEPS = 1000
private fun sq(x: Int) = x * x

private val TRACK_HEIGHT = 190.dp
private val TRACK_WIDTH = 14.dp
private val RING = 1.5.dp
private val TOUCH_WIDTH = 40.dp
private val THUMB = 24.dp
private val THUMB_HELD = 36.dp
// While held, the thumb steps aside so the finger doesn't hide the colour
private val THUMB_ASIDE = (-40).dp

/**
 * The vertical colour bar on the text tool's trailing edge: 14 x 190 dp, in a touch strip 40 dp wide. A tap
 * or a drag picks; the thumb grows and steps 40 dp aside while held (120 ms).
 */
@Composable
internal fun ColourSlider(fraction: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    var held by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    val thumb by animateDpAsState(if (held) THUMB_HELD else THUMB, tween(120, easing = EditorEase), label = "thumb")
    val aside by animateDpAsState(if (held) THUMB_ASIDE else 0.dp, tween(120, easing = EditorEase), label = "aside")
    val brush = remember { Brush.verticalGradient(SLIDER_STOPS.map { Color(it) }) }
    val current = Color(colourAt(fraction))
    Box(
        modifier
            .size(width = TOUCH_WIDTH, height = TRACK_HEIGHT)
            .semantics {
                contentDescription = str(R.string.colour_slider_text_colour)
                stateDescription = "${(fraction * 100).roundToInt()}%"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f, steps = 0)
                setProgress { v ->
                    change(v.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    change((down.position.y / size.height).coerceIn(0f, 1f))
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val c = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            change((c.position.y / size.height).coerceIn(0f, 1f))
                        }
                    } finally {
                        held = false
                    }
                }
            },
    ) {
        // A white ring 1.5 dp outside the 14 dp track
        Box(
            Modifier
                .align(Alignment.Center)
                .width(TRACK_WIDTH + RING * 2)
                .fillMaxHeight()
                .shadow(3.dp, RoundedCornerShape(TRACK_WIDTH))
                .background(Color.White, RoundedCornerShape(TRACK_WIDTH))
                .padding(RING)
                .background(brush, RoundedCornerShape(TRACK_WIDTH / 2)),
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset((aside).roundToPx(), (fraction * TRACK_HEIGHT.toPx() - thumb.toPx() / 2).roundToInt()) }
                .size(thumb)
                .shadow(4.dp, CircleShape)
                .background(current, CircleShape)
                .border(2.5.dp, Color.White, CircleShape),
        )
    }
}
