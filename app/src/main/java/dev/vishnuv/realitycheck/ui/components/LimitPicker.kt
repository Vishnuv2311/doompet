package dev.vishnuv.realitycheck.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The limit sheets' − and +, their ruler and presets (owner's pick C for choosing, 2026-11-10): hold − or + to run,
// faster after half a second; a ruler under the number scrolls with it; one pill slides behind the chosen preset;
// each step ticks, and at a bound the number pushes back with a firm tick instead of doing nothing.

/** The number's push back at a bound: 6 dp toward where it was pushed, and back. Put [modifier] on the number. */
@Stable
class BoundNudge internal constructor(private val scope: CoroutineScope, private val motion: Boolean) {
    private val x = Animatable(0f)

    val modifier: Modifier = Modifier.graphicsLayer { translationX = x.value * density }

    fun push(direction: Int) {
        if (!motion) return
        scope.launch {
            x.snapTo(0f)
            x.animateTo(0f, keyframes {
                durationMillis = 320
                6f * direction at 96
            })
        }
    }
}

@Composable
fun rememberBoundNudge(): BoundNudge {
    val scope = rememberCoroutineScope()
    val motion = rememberMotionOn()
    return remember(scope, motion) { BoundNudge(scope, motion) }
}

/**
 * A round − or + that steps once on a tap, and runs while held: the first repeat after half a second, then faster,
 * down to one step every 60 ms. [onStep] says whether the value moved; when it can't, [onBound] is told and the
 * run stops. A drag that starts here is left to the sheet.
 */
@Composable
fun HoldStepButton(
    icon: ImageVector,
    description: String,
    fill: Color,
    onStep: () -> Boolean,
    onBound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = rememberRcPress()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    val bound by rememberUpdatedState(onBound)
    // One step with its feel: a tick, or the bound's firm one
    fun once(): Boolean = step().also { moved ->
        if (moved) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        else {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            bound()
        }
    }
    Box(
        modifier
            .rcPressScale(press)
            .size(64.dp)
            .clip(CircleShape)
            .background(fill)
            .indication(press.source, ripple())
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pressed = PressInteraction.Press(down.position)
                    press.source.tryEmit(pressed)
                    var ran = false
                    val run = scope.launch {
                        delay(HOLD_MS)
                        ran = true
                        var wait = FIRST_REPEAT_MS
                        while (once()) {
                            delay(wait)
                            wait = (wait * SPEED_UP).toLong().coerceAtLeast(FASTEST_MS)
                        }
                    }
                    val up = waitForUpOrCancellation()
                    run.cancel()
                    if (up != null) {
                        press.source.tryEmit(PressInteraction.Release(pressed))
                        if (!ran) once()
                    } else {
                        press.source.tryEmit(PressInteraction.Cancel(pressed))
                    }
                }
            }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = description
                onClick { once(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(28.dp))
    }
}

/**
 * Ticks that scroll under the number with [value], the needle in the middle. [dpPerUnit] is how far one unit
 * moves it; a tick every [tickEvery] units, a long one every [longEvery]. Only ticks from 0 to [max] are drawn.
 */
@Composable
fun LimitRuler(value: Int, max: Int, tickEvery: Int, longEvery: Int, dpPerUnit: Dp, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val shown by animateFloatAsState(value.toFloat(), if (motion) RcMotion.settle() else snap(), label = "ruler")
    val tick = c.textTertiary
    val needle = c.accent
    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .clearAndSetSemantics { }
            // The ends fade out, so the ticks run off softly
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.22f to Color.Black, 0.78f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        val unit = dpPerUnit.toPx()
        val mid = size.width / 2
        val reach = mid / unit
        val first = ((shown - reach) / tickEvery).toInt().coerceAtLeast(0) * tickEvery
        val last = (shown + reach).toInt().coerceAtMost(max)
        val width = 1.5.dp.toPx()
        var t = first
        while (t <= last) {
            val x = mid + (t - shown) * unit
            val long = t % longEvery == 0
            val h = if (long) 16.dp.toPx() else 8.dp.toPx()
            drawLine(tick, Offset(x, size.height - h), Offset(x, size.height), width, StrokeCap.Round)
            t += tickEvery
        }
        drawLine(needle, Offset(mid, 0f), Offset(mid, size.height), 2.5.dp.toPx(), StrokeCap.Round)
    }
}

/**
 * The presets in a row, one pill sliding behind the chosen one (none when the value isn't a preset). A preset
 * that can't be chosen is greyed and says so.
 */
@Composable
fun PresetRow(
    presets: List<Int>,
    selected: Int,
    well: Color,
    label: (Int) -> String,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (Int) -> Boolean = { true },
    unavailable: String? = null,
) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val motion = rememberMotionOn()
    val gap = 8.dp
    val shape = RoundedCornerShape(14.dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(48.dp)) {
        val n = presets.size.coerceAtLeast(1)
        val each = (maxWidth - gap * (n - 1)) / n
        val index = presets.indexOf(selected)
        val x by animateDpAsState((each + gap) * index.coerceAtLeast(0), if (motion) RcMotion.settle() else snap(), label = "pill")
        val shown by animateFloatAsState(if (index >= 0) 1f else 0f, tween(150), label = "pillShown")
        Row(Modifier.fillMaxWidth().fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            presets.forEach { _ -> Box(Modifier.weight(1f).fillMaxHeight().clip(shape).background(well)) }
        }
        Box(Modifier.offset(x = x).width(each).fillMaxHeight().alpha(shown).clip(shape).background(c.selected))
        Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            presets.forEach { preset ->
                val on = preset == selected
                val can = enabled(preset)
                val ink by animateColorAsState(
                    when {
                        on -> c.onSelected
                        can -> c.textPrimary
                        else -> c.textTertiary
                    },
                    tween(150),
                    label = "presetText",
                )
                val press = rememberRcPress()
                Box(
                    Modifier
                        .weight(1f)
                        .rcPressScale(press)
                        .fillMaxHeight()
                        .clip(shape)
                        .selectable(selected = on, enabled = can, interactionSource = press.source, indication = ripple(), role = Role.RadioButton) {
                            if (!on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onPick(preset)
                        }
                        .then(if (can || unavailable == null) Modifier else Modifier.semantics { stateDescription = unavailable }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(preset), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = ink, maxLines = 1)
                }
            }
        }
    }
}

// Hold this long before − or + starts to run, then wait this long between the first steps, a little less each time
private const val HOLD_MS = 450L
private const val FIRST_REPEAT_MS = 220L
private const val SPEED_UP = 0.82
private const val FASTEST_MS = 60L
