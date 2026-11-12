package dev.vishnuv.realitycheck.ui.components

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// How the app shows that something went wrong (owner's pick, 2026-11-06: option A, "right where it happened",
// plus option C's bottom sheet for the two moments that stop you: a paid scene that failed and an import that
// won't open). Options and copy rules: .agent/errors/site.
// - ProblemLine: under the field, inside the card, at the top of the list. One soft red mark, a short line, a button.
// - problemShake: wrong input shakes what was wrong, once.
// - ProblemPill: a quick failure (a save, a send) at the bottom with Try again. It replaces toasts.
// - ProblemSheet: a failure that stops you.
// Motion is small and plays once; nothing loops. With animations off in system settings it all just appears.
// Words never carry technical text (exception messages, file names, server words): map them to copy first.

/** False when the phone has animations turned off in system settings. */
@Composable
fun rememberMotionOn(): Boolean {
    val context = LocalContext.current
    return remember { motionOn(context) }
}

/**
 * How long something with words and a button stays before it leaves by itself: [ms], or longer when the user set
 * Accessibility's "Time to take action" (Android 10 and up), so TalkBack and switch users can reach the button.
 */
@Composable
fun rememberActionTimeout(ms: Long): Long {
    val context = LocalContext.current
    return remember(ms) { actionTimeout(context, ms) }
}

fun actionTimeout(context: Context, ms: Long): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ms
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return ms
    val flags = AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT
    return manager.getRecommendedTimeoutMillis(ms.toInt(), flags).toLong().coerceAtLeast(ms)
}

enum class ProblemIcon(val vector: ImageVector) {
    ALERT(Icons.Rounded.PriorityHigh),
    OFFLINE(Icons.Rounded.WifiOff),
    PICTURE(Icons.Rounded.HideImage),
}

private val Out = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private const val GROW_MS = 220
private const val NUDGE_MS = 360
private const val PILL_MS = 4000L

/** The soft red mark. It nudges once (−8°, +6°, 0) when it first shows. */
@Composable
fun ProblemMark(icon: ProblemIcon = ProblemIcon.ALERT, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        delay(GROW_MS - 60L)
        turn.animateTo(0f, keyframes {
            durationMillis = NUDGE_MS
            -8f at NUDGE_MS * 35 / 100
            6f at NUDGE_MS * 70 / 100
        })
    }
    Box(
        modifier
            .size(size)
            .graphicsLayer { rotationZ = turn.value }
            .clip(CircleShape)
            .background(c.danger.copy(alpha = if (c.isDark) 0.18f else 0.11f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.vector, contentDescription = null, tint = c.danger, modifier = Modifier.size(size * 0.58f))
    }
}

/**
 * A problem where it happened. Null [text] hides it; a new text opens it (grows and fades in, 220 ms) and the
 * mark nudges. [head] is a short bold line above [text]. [boxed] sits it on a card, for the top of a list.
 * Screen readers hear it when it changes.
 */
@Composable
fun ProblemLine(
    text: String?,
    modifier: Modifier = Modifier,
    head: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    icon: ProblemIcon = ProblemIcon.ALERT,
    boxed: Boolean = false,
) {
    val motion = rememberMotionOn()
    // Keeps the last words while it closes
    var last by remember { mutableStateOf<Shown?>(null) }
    val now = text?.let { Shown(it, head, action, onAction, icon) }
    if (now != null) SideEffect { last = now }
    val content = now ?: last
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = if (motion) expandVertically(tween(GROW_MS, easing = Out)) + fadeIn(tween(GROW_MS, easing = Out)) else EnterTransition.None,
        exit = if (motion) shrinkVertically(tween(160)) + fadeOut(tween(160)) else ExitTransition.None,
    ) {
        val shown = content ?: return@AnimatedVisibility
        key(shown.text, shown.head) { ProblemBody(shown, boxed) }
    }
}

private data class Shown(val text: String, val head: String?, val action: String?, val onAction: (() -> Unit)?, val icon: ProblemIcon)

@Composable
private fun ProblemBody(shown: Shown, boxed: Boolean) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (boxed) 0.dp else 8.dp)
            .then(if (boxed) Modifier.clip(shape).background(c.card).padding(horizontal = 12.dp, vertical = 10.dp) else Modifier)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = if (boxed) Alignment.CenterVertically else Alignment.Top,
    ) {
        ProblemMark(shown.icon, Modifier.padding(top = if (boxed) 0.dp else 1.dp))
        Column(Modifier.weight(1f)) {
            if (shown.head != null) {
                Text(shown.head, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
            }
            Text(
                shown.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (shown.head != null) c.textSecondary else c.textPrimary,
            )
            if (!boxed && shown.action != null && shown.onAction != null) {
                Text(
                    shown.action,
                    style = MaterialTheme.typography.labelLarge,
                    color = c.accentText,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = shown.onAction)
                        .padding(vertical = 6.dp),
                )
            }
        }
        if (boxed && shown.action != null && shown.onAction != null) {
            Text(
                shown.action,
                style = MaterialTheme.typography.labelLarge,
                color = c.onInk,
                maxLines = 1,
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(c.ink)
                    .clickable(role = Role.Button, onClick = shown.onAction)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * Each time [key] changes to something other than null: one Reject tick (at most once per 2 s, [RejectTick]), and a
 * decaying shake sideways, 8 dp at first, about 420 ms (owner's pick, 2026-11-10). With animations off only the tick.
 * Pair it with a marked field ([problemField]) and a [ProblemLine] under it.
 */
fun Modifier.problemShake(key: Any?): Modifier = composed {
    val motion = rememberMotionOn()
    val haptics = LocalHapticFeedback.current
    val x = remember { Animatable(0f) }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        RejectTick.play(haptics)
        if (!motion) return@LaunchedEffect
        x.animateTo(0f, keyframes {
            durationMillis = SHAKE_MS
            -8f at SHAKE_MS * 20 / 100 using FastOutSlowInEasing
            6.4f at SHAKE_MS * 40 / 100 using FastOutSlowInEasing
            -4f at SHAKE_MS * 60 / 100 using FastOutSlowInEasing
            2f at SHAKE_MS * 80 / 100 using FastOutSlowInEasing
        })
    }
    graphicsLayer { translationX = x.value * density }
}

private const val SHAKE_MS = 420

/** A field that was wrong: a danger edge and a pale wash of it over [fill], faded in. Put it where the field's background goes. */
fun Modifier.problemField(wrong: Boolean, fill: Color, shape: Shape): Modifier = composed {
    val c = RcTheme.colors
    val wash by animateColorAsState(if (wrong) lerp(fill, c.danger, 0.08f) else fill, tween(200), label = "fieldWash")
    val edge by animateColorAsState(if (wrong) c.danger else c.danger.copy(alpha = 0f), tween(200), label = "fieldEdge")
    background(wash, shape).border(1.5.dp, edge, shape)
}

/**
 * Quick failures, at the bottom of the screen: "Couldn't save the design. Try again". MainActivity owns one and
 * draws it over every screen ([ProblemPillHost]); screens reach it through [LocalProblemPill]. It leaves after
 * 4 s (longer when Accessibility's "Time to take action" asks, [rememberActionTimeout]); a tap on it keeps it
 * until a second tap.
 */
@Stable
class ProblemPill {
    internal var shown by mutableStateOf<PillMessage?>(null)
    private var next = 0L

    fun show(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
        shown = PillMessage(text, action, onAction, next++)
    }

    fun hide() {
        shown = null
    }
}

internal data class PillMessage(val text: String, val action: String?, val onAction: (() -> Unit)?, val id: Long)

/** The app's pill. Without MainActivity's (previews, other activities) messages go nowhere. */
val LocalProblemPill = staticCompositionLocalOf { ProblemPill() }

@Composable
fun ProblemPillHost(pill: ProblemPill, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    var last by remember { mutableStateOf<PillMessage?>(null) }
    val now = pill.shown
    if (now != null) SideEffect { last = now }
    val content = now ?: last
    var held by remember { mutableStateOf(false) }
    val left = remember { Animatable(1f) }
    // 4 s, or the longer time the user asked for in Accessibility settings
    val shownMs = rememberActionTimeout(PILL_MS)
    LaunchedEffect(pill.shown?.id) {
        held = false
        val now = pill.shown ?: return@LaunchedEffect
        left.snapTo(1f)
        if (motion) launch { left.animateTo(0f, tween(shownMs.toInt(), delayMillis = 320, easing = LinearEasing)) }
        delay(shownMs + 320)
        if (!held && pill.shown?.id == now.id) pill.hide()
    }
    AnimatedVisibility(
        visible = pill.shown != null,
        modifier = modifier,
        enter = if (motion) {
            slideInVertically(spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) { it / 2 } + fadeIn(tween(180))
        } else EnterTransition.None,
        exit = if (motion) slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(220)) else ExitTransition.None,
    ) {
        val m = content ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(18.dp)
        val line = c.accent
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(c.ink)
                // TalkBack says what the tap does: keep the pill, then close it
                .clickable(onClickLabel = stringResource(if (held) R.string.problem_close else R.string.problem_keep)) {
                    if (held) pill.hide() else held = true
                }
                .drawBehind {
                    if (!held && left.value > 0f) {
                        drawLine(line, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width * left.value, size.height - 1.dp.toPx()), 2.dp.toPx())
                    }
                }
                .semantics { liveRegion = LiveRegionMode.Assertive }
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                .heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(m.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.onInk, modifier = Modifier.weight(1f))
            if (m.action != null && m.onAction != null) {
                Text(
                    m.action,
                    style = MaterialTheme.typography.labelLarge,
                    color = c.accent,
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { pill.hide(); m.onAction.invoke() }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                )
            } else {
                Spacer(Modifier.width(10.dp))
            }
        }
    }
}

/**
 * A failure that stops you, in a bottom sheet: a round icon that grows in with one ripple, a bold [head], one
 * line of [text], a big button and maybe a quiet second one. Each part rises in after the sheet (40 ms apart).
 * [accent] makes the main button the screen's orange one (Make it again); otherwise it is ink.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProblemSheet(
    head: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    icon: ProblemIcon = ProblemIcon.ALERT,
    accent: Boolean = false,
) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        ProblemSheetContent(head, text, primary, onPrimary, secondary, onSecondary, icon, accent)
    }
}

@Composable
internal fun ProblemSheetContent(
    head: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String?,
    onSecondary: (() -> Unit)?,
    icon: ProblemIcon,
    accent: Boolean,
) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    // One clock for the whole entrance: icon at 220 ms, ripple at 360 ms, the rest from 300 ms, 40 ms apart
    val t = remember { Animatable(if (motion) 0f else ENTRANCE_MS.toFloat()) }
    LaunchedEffect(Unit) { if (motion) t.animateTo(ENTRANCE_MS.toFloat(), tween(ENTRANCE_MS, easing = LinearEasing)) }
    fun Modifier.rise(order: Int) = graphicsLayer {
        val p = Out.transform(((t.value - 300f - 40f * order) / 260f).coerceIn(0f, 1f))
        alpha = p
        translationY = (1f - p) * 8.dp.toPx()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val ring = c.danger
        Box(
            Modifier
                .size(64.dp)
                .drawBehind {
                    val p = ((t.value - 360f) / 600f).coerceIn(0f, 1f)
                    if (p > 0f && p < 1f) {
                        drawCircle(ring.copy(alpha = 0.7f * (1f - p)), radius = size.minDimension / 2f * (1f + 0.7f * p), style = Stroke(2.dp.toPx()))
                    }
                }
                .graphicsLayer {
                    val p = ((t.value - 220f) / 500f).coerceIn(0f, 1f)
                    val s = 0.6f + 0.4f * overshoot(p)
                    scaleX = s
                    scaleY = s
                    alpha = (p * 3f).coerceAtMost(1f)
                },
            contentAlignment = Alignment.Center,
        ) {
            ProblemMark(icon, size = 64.dp)
        }
        Spacer(Modifier.height(16.dp))
        Text(head, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.rise(0))
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.rise(1))
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().rise(2)) {
            if (accent) RcAccentButton(primary, onPrimary, Modifier.fillMaxWidth()) else RcPrimaryButton(primary, onPrimary, Modifier.fillMaxWidth())
        }
        if (secondary != null && onSecondary != null) {
            Spacer(Modifier.height(4.dp))
            RcTextAction(secondary, onSecondary, Modifier.fillMaxWidth().rise(3))
        }
    }
}

private const val ENTRANCE_MS = 1000

// Rises a little past 1 and settles, like the sheet's spring
private fun overshoot(p: Float): Float {
    val s = 1.7f
    val x = p - 1f
    return x * x * ((s + 1f) * x + s) + 1f
}
