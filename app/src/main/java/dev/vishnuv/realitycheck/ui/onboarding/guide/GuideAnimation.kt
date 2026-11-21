package dev.vishnuv.realitycheck.ui.onboarding.guide

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcChevron
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min


// Laid out at this size, then scaled to fit, so the mock reads the same in the card and in a small PiP window
internal val DESIGN_WIDTH = 280.dp
internal val DESIGN_HEIGHT = 240.dp

/** The fingertip and what its press did, for the step on screen. */
private class Gesture {
    val travel = Animatable(0f)
    val alpha = Animatable(0f)
    var pressed by mutableStateOf(false)
    var acted by mutableStateOf(false)
}

// One step: pause, slide the finger onto the target, press, lift away, hold the result. Only the moves draw frames
private suspend fun Gesture.play() {
    acted = false
    travel.snapTo(0f)
    alpha.snapTo(0f)
    delay(400)
    coroutineScope {
        launch { alpha.animateTo(1f, tween(250)) }
        travel.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    pressed = true
    delay(150)
    acted = true
    pressed = false
    delay(350)
    alpha.animateTo(0f, tween(300))
    delay(900)
}

/**
 * A mock Settings screen acting out each step in turn: our icon and name in a list, a finger tapping the row or
 * flipping its switch, or the confirm dialog's button. [showCaption] adds the step's text under it (the PiP window
 * has no other text); [onStep] reports the step on screen.
 */
@Composable
internal fun GuideAnimation(
    steps: List<GuideStep>,
    modifier: Modifier = Modifier,
    showCaption: Boolean = false,
    onStep: (Int) -> Unit = {},
) {
    val c = RcTheme.colors
    var index by remember { mutableIntStateOf(0) }
    val gesture = remember { Gesture() }
    val reportStep by rememberUpdatedState(onStep)
    LaunchedEffect(steps) {
        while (true) {
            reportStep(index)
            gesture.play()
            index = (index + 1) % steps.size
        }
    }
    BoxWithConstraints(
        // Dark has no white slab: the panel is the sheet colour and the text on it is the normal text colours
        modifier.clip(RoundedCornerShape(20.dp)).background(if (c.isDark) c.sheet else c.ink),
        contentAlignment = Alignment.Center,
    ) {
        val scale = min(maxWidth / DESIGN_WIDTH, maxHeight / DESIGN_HEIGHT)
        Column(
            Modifier
                .requiredSize(DESIGN_WIDTH, DESIGN_HEIGHT)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "guideStep",
            ) { i ->
                // The outgoing step keeps its finished state while it fades rather than replaying from the start
                val live = i == index
                MockScreen(steps[i], acted = !live || gesture.acted, gesture = gesture.takeIf { live })
            }
            if (showCaption) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(steps[index].text),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (c.isDark) c.textPrimary else c.onInk,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (steps.size > 1) {
                Spacer(Modifier.height(8.dp))
                StepDots(steps.size, index)
            }
        }
    }
}

@Composable
private fun MockScreen(step: GuideStep, acted: Boolean, gesture: Gesture?) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .padding(8.dp)
    ) {
        when (step.action) {
            StepAction.CONFIRM -> ConfirmDialog(step.label ?: R.string.guide_button_allow, acted, gesture)
            StepAction.TAP_ROW, StepAction.TOGGLE -> {
                PlaceholderRow()
                val row = @Composable {
                    TargetRow(step.label, highlighted = step.action == StepAction.TAP_ROW && acted) {
                        if (step.action == StepAction.TOGGLE) {
                            Box(contentAlignment = Alignment.Center) {
                                RcSwitch(checked = if (step.turnsOff) !acted else acted, onCheckedChange = null)
                                Finger(gesture)
                            }
                        } else {
                            RcChevron()
                        }
                    }
                }
                if (step.action == StepAction.TAP_ROW) {
                    Box(contentAlignment = Alignment.Center) {
                        row()
                        Finger(gesture)
                    }
                } else {
                    row()
                }
                PlaceholderRow()
            }
        }
    }
}

/** Our app's row, or a category row like Installed apps when [label] is set. */
@Composable
private fun TargetRow(label: Int?, highlighted: Boolean, trailing: @Composable () -> Unit) {
    val c = RcTheme.colors
    val background by animateColorAsState(if (highlighted) c.border else Color.Transparent, label = "rowPress")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label == null) {
            AppIcon(Modifier.size(28.dp))
        } else {
            Box(Modifier.size(28.dp).clip(CircleShape).background(c.switchTrackOff))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(label ?: R.string.app_name),
            style = MaterialTheme.typography.titleSmall,
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

// Stand-ins for the other apps in the list, so ours reads as one row among many
@Composable
private fun PlaceholderRow() {
    val c = RcTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(c.border))
        Spacer(Modifier.width(10.dp))
        Bar(0.55f)
    }
}

@Composable
private fun ConfirmDialog(button: Int, acted: Boolean, gesture: Gesture?) {
    val c = RcTheme.colors
    val buttonBackground by animateColorAsState(if (acted) c.border else Color.Transparent, label = "buttonPress")
    Column(Modifier.padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Bar(0.7f)
        }
        Spacer(Modifier.height(14.dp))
        Bar(1f)
        Spacer(Modifier.height(8.dp))
        Bar(0.8f)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            // Android's turn-off dialog pairs Turn off with Keep on; its grant dialogs with Deny
            Text(
                stringResource(if (button == R.string.guide_button_turn_off) R.string.guide_button_keep_on else R.string.guide_button_deny),
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Box(contentAlignment = Alignment.Center) {
                Text(
                    stringResource(button),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(buttonBackground)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Finger(gesture)
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(8.dp)
            .clip(CircleShape)
            .background(RcTheme.colors.border)
    )
}

@Composable
private fun AppIcon(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap(96, 96).asImageBitmap()
    }
    Image(icon, contentDescription = null, modifier = modifier)
}

/** A fingertip that slides in from the lower right, presses its target and lifts away; none on an outgoing step. */
@Composable
private fun Finger(gesture: Gesture?) {
    if (gesture == null) return
    Box(
        Modifier
            .size(28.dp)
            .graphicsLayer {
                val away = 1f - gesture.travel.value
                translationX = away * 36.dp.toPx()
                translationY = away * 36.dp.toPx()
                alpha = gesture.alpha.value
                val scale = if (gesture.pressed) 0.8f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(RcTheme.colors.textPrimary.copy(alpha = 0.35f))
            .border(2.dp, RcTheme.colors.card, CircleShape)
    )
}

@Composable
private fun StepDots(count: Int, current: Int) {
    val c = RcTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (c.isDark) (if (i == current) c.textPrimary else c.textSecondary)
                        else (if (i == current) c.onInk else c.onInkSecondary)
                    )
            )
        }
    }
}
