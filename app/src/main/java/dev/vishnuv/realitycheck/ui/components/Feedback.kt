package dev.vishnuv.realitycheck.ui.components

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// How the app answers a touch, and how things move (owner's picks, 2026-11-10, from the feedback lab in
// tools/ios-feedback-lab): every button shrinks a little while pressed and springs back, ripple kept; numbers
// roll; haptics only where something happened (a step, a switch, a save, a wrong input), never on a tap that only
// opens something, never on a hit. With animations off in system settings things change in place.

object RcMotion {
    // How far a pressed control shrinks, and how fast
    const val PRESS_SCALE = 0.96f
    const val PRESS_DOWN_MS = 90

    // The lab's spring (stiffness 420, damping 30): settles with a hint of overshoot
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = 0.73f, stiffness = 420f)

    // The playful one, for the pet's hop and its flight between screens
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.42f, stiffness = 378f)
}

/** False when the phone has animations turned off in system settings. */
fun motionOn(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/**
 * One control's press: its ripple and its shrink share this. Put [rcPressScale] first in the control's chain, so
 * its background shrinks too, and pass the same press to [rcButton].
 */
@Stable
class RcPress internal constructor() {
    val source = MutableInteractionSource()
}

@Composable
fun rememberRcPress(): RcPress = remember { RcPress() }

/** Shrinks everything after it in the chain while [press] is down, then springs back. A quick tap still shows the whole press. */
fun Modifier.rcPressScale(press: RcPress, scale: Float = RcMotion.PRESS_SCALE): Modifier =
    this then PressScaleElement(press.source, scale)

private data class PressScaleElement(val source: InteractionSource, val scale: Float) : ModifierNodeElement<PressScaleNode>() {
    override fun create() = PressScaleNode(source, scale)
    override fun update(node: PressScaleNode) = node.update(source, scale)
}

private class PressScaleNode(private var source: InteractionSource, private var scale: Float) :
    Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    private val value = Animatable(1f)
    private var collecting: Job? = null

    override fun onAttach() = collect()

    fun update(source: InteractionSource, scale: Float) {
        this.scale = scale
        if (this.source != source) {
            this.source = source
            if (isAttached) collect()
        }
    }

    private fun collect() {
        collecting?.cancel()
        if (!motionOn(currentValueOf(LocalContext))) return
        collecting = coroutineScope.launch {
            val presses = mutableListOf<PressInteraction.Press>()
            var moving: Job? = null
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> presses += i
                    is PressInteraction.Release -> presses -= i.press
                    is PressInteraction.Cancel -> presses -= i.press
                    else -> return@collect
                }
                moving?.cancel()
                moving = launch {
                    if (presses.isNotEmpty()) {
                        value.animateTo(scale, tween(RcMotion.PRESS_DOWN_MS, easing = FastOutSlowInEasing))
                    } else {
                        val left = (value.value - scale) / (1f - scale)
                        if (left > 0.05f) value.animateTo(scale, tween((left * RcMotion.PRESS_DOWN_MS).toInt().coerceAtLeast(30), easing = FastOutSlowInEasing))
                        value.animateTo(1f, RcMotion.settle())
                    }
                }
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = value.value
                scaleX = s
                scaleY = s
            }
        }
    }
}

/**
 * A number whose characters roll as it changes: up when it grows, down when it shrinks, each place on its own.
 * TalkBack reads the whole text once.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, rising: Boolean = true) {
    val motion = rememberMotionOn()
    Row(modifier.clipToBounds().clearAndSetSemantics { this.text = AnnotatedString(text) }, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { i, ch ->
            // Keyed from the right, so 95 to 100 keeps the places lined up
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        if (!motion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (rising) {
                            (slideInVertically(RcMotion.settle<IntOffset>()) { it } + fadeIn(tween(160))) togetherWith (slideOutVertically(RcMotion.settle<IntOffset>()) { -it } + fadeOut(tween(120)))
                        } else {
                            (slideInVertically(RcMotion.settle<IntOffset>()) { -it } + fadeIn(tween(160))) togetherWith (slideOutVertically(RcMotion.settle<IntOffset>()) { it } + fadeOut(tween(120)))
                        }
                    },
                    label = "roll",
                ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** [RollingText] for a number that rolls up when it grows and down when it shrinks. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier, format: (Int) -> String = { it.toString() }) {
    // The last value and which way it went; written while composing, which is safe for the same value
    val last = remember { intArrayOf(value, 1) }
    if (value != last[0]) {
        last[1] = if (value > last[0]) 1 else -1
        last[0] = value
    }
    RollingText(format(value), style, color, modifier, rising = last[1] > 0)
}

/**
 * A placeholder in the shape of what is coming: [base], with a soft light sweeping across every 1.4 s while it is on
 * screen. With animations off it holds still. It stops the moment the caller swaps it for the real thing.
 */
fun Modifier.rcShimmer(base: Color, light: Color): Modifier = composed {
    val motion = rememberMotionOn()
    if (!motion) return@composed background(base)
    val sweep = rememberInfiniteTransition(label = "shimmer")
    val x by sweep.animateFloat(-0.6f, 1.6f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "shimmerX")
    drawBehind {
        drawRect(base)
        val w = size.width
        // The band fades to its own colour, not to transparent black, so a white sweep has no grey edge
        val clear = light.copy(alpha = 0f)
        drawRect(Brush.linearGradient(listOf(clear, light, clear), start = Offset(w * (x - 0.5f), 0f), end = Offset(w * x, size.height)))
    }
}

/**
 * The haptic for a wrong input, at most once per 2 s however many tries: the first failure says so, and
 * tapping again and again doesn't buzz again and again.
 */
object RejectTick {
    private var last = 0L

    fun play(haptics: HapticFeedback) {
        val now = SystemClock.uptimeMillis()
        if (now - last < 2_000L) return
        last = now
        haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
}
