package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.rcClickable
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberActionTimeout
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

// After Use this scene: says what happened and offers it back for a few seconds (owner's pick C, 2026-11-10). It
// springs up from the bottom; a ring around Undo drains over the 5 s, so the time left shows; a swipe sideways
// sends it away early. Sits above the page's bottom button; the box around it takes no touches. Null [undo] takes
// it away, with the last words kept while it leaves.
@Composable
fun PickUndoBar(undo: PickUndo?, name: String, onUndo: () -> Unit, onGone: () -> Unit) {
    val motion = rememberMotionOn()
    val density = LocalDensity.current
    var last by remember { mutableStateOf<Pair<PickUndo, String>?>(null) }
    val now = undo?.let { it to name }
    if (now != null) SideEffect { last = now }
    val shown = now ?: last
    Box(
        Modifier.fillMaxSize().navigationBarsPadding().padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, bottom = ABOVE_BUTTON_DP.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = undo != null,
            enter = if (motion) {
                slideInVertically(RcMotion.bouncy()) { with(density) { RISE_DP.dp.roundToPx() } } + fadeIn(tween(160))
            } else EnterTransition.None,
            exit = if (motion) {
                slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it / 2 } + fadeOut(tween(220))
            } else ExitTransition.None,
        ) {
            val (u, n) = shown ?: return@AnimatedVisibility
            UndoBar(u, n, motion, onUndo, onGone)
        }
    }
}

@Composable
private fun UndoBar(undo: PickUndo, name: String, motion: Boolean, onUndo: () -> Unit, onGone: () -> Unit) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val gone by rememberUpdatedState(onGone)
    val left = remember(undo) { Animatable(1f) }
    val swipe = remember(undo) { Animatable(0f) }
    val far = with(LocalDensity.current) { SWIPE_AWAY_DP.dp.toPx() }
    // 5 s, or the longer time the user asked for in Accessibility settings; the ring drains over the same time
    val shownMs = rememberActionTimeout(SHOWN_MS)
    LaunchedEffect(undo) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (motion) launch { left.animateTo(0f, tween(shownMs.toInt(), easing = LinearEasing)) }
        delay(shownMs)
        gone()
    }
    Row(
        Modifier
            .offset { IntOffset(swipe.value.roundToInt(), 0) }
            .graphicsLayer { alpha = (1f - abs(swipe.value) / (far * 3f)).coerceIn(0f, 1f) }
            .pointerInput(undo) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(swipe.value) > far) {
                                swipe.animateTo(swipe.value.sign * size.width, tween(160))
                                gone()
                            } else {
                                swipe.animateTo(0f, RcMotion.settle())
                            }
                        }
                    },
                    onDragCancel = { scope.launch { swipe.animateTo(0f, RcMotion.settle()) } },
                ) { change, dx ->
                    change.consume()
                    scope.launch { swipe.snapTo(swipe.value + dx) }
                }
            }
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.ink)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.scene_now_using, name),
            style = MaterialTheme.typography.bodySmall,
            color = c.onInk,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        val press = rememberRcPress()
        val track = c.onInk.copy(alpha = 0.25f)
        val ring = c.accent
        Row(
            Modifier
                .rcPressScale(press)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .rcClickable(press) {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onUndo()
                }
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The time left: a full ring when it shows, empty when it goes
            if (motion) {
                Box(
                    Modifier.size(22.dp).drawBehind {
                        val stroke = 2.5.dp.toPx()
                        val inset = stroke / 2
                        val arc = Size(size.width - stroke, size.height - stroke)
                        drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                        drawArc(ring, -90f, 360f * left.value, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    },
                )
            }
            Text(
                stringResource(R.string.scene_undo),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = c.onInk,
            )
        }
    }
}

private const val SHOWN_MS = 5_000L
private const val ABOVE_BUTTON_DP = 92
// How far it rises in from, and how far a swipe must go to send it away
private const val RISE_DP = 40
private const val SWIPE_AWAY_DP = 90
