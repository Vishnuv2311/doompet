package dev.vishnuv.realitycheck.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ripple
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.getValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcColors
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The Night stage's shared parts: the orange action, choice chips and segments, the confirm dialog, the frame
// tile, the text action and the footer. Screens build on these instead of styling their own.

/** Cards that hold art: white in light, a step above the background in dark. */
val RcColors.tile: Color get() = if (isDark) Color(0xFF171412) else Color(0xFFFFFFFF)

/** The edge of a [tile]. */
val RcColors.tileLine: Color get() = if (isDark) Color(0xFF332D29) else Color(0xFFE6E6E9)

/** The label on a [RcColors.danger] fill. */
val RcColors.onDanger: Color get() = if (isDark) Color(0xFF160C04) else Color(0xFFFFFFFF)

/** The one orange action on a screen. Same shape as [RcPrimaryButton]. */
@Composable
fun RcAccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    maxLines: Int = 1,
    // Waiting on what it started: the label stays, a small spinner follows it, and taps do nothing
    busy: Boolean = false,
) {
    val c = RcTheme.colors
    // Off in dark: the faded orange would carry its dark label at about 2:1, so it goes to a card with grey words.
    // Light keeps the faded orange.
    val off = !enabled && !busy && c.isDark
    NightButton(
        text, onClick, modifier, enabled, icon,
        container = if (off) c.card else c.accent,
        content = if (off) c.textSecondary else c.onAccent,
        maxLines = maxLines,
        line = if (off) c.cardLine else Color.Transparent,
        busy = busy,
        fadeWhenOff = !off,
    )
}

// The shape of RcPrimaryButton and RcSecondaryButton with the colours given; the label may wrap to two lines.
@Composable
private fun NightButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    container: Color,
    content: Color,
    maxLines: Int = 1,
    line: Color = Color.Transparent,
    busy: Boolean = false,
    // False when the caller already gave the off colours
    fadeWhenOff: Boolean = true,
) {
    val press = rememberRcPress()
    val busyWord = stringResource(R.string.rc_busy)
    Row(
        modifier = modifier
            .rcPressScale(press)
            .heightIn(min = RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (enabled || busy || !fadeWhenOff) container else container.copy(alpha = 0.4f))
            .rcLine(line, RoundedCornerShape(RcDimens.ButtonRadius))
            .rcButton(text, enabled = enabled && !busy, press = press, onClick = onClick)
            .then(if (busy) Modifier.semantics { stateDescription = busyWord } else Modifier)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
        if (busy) {
            Spacer(Modifier.width(10.dp))
            CircularProgressIndicator(Modifier.size(16.dp), color = content, trackColor = content.copy(alpha = 0.25f), strokeWidth = 2.dp)
        }
    }
}

/** A pill to pick one of a few: the chosen colour (ink in light, orange in dark), a card otherwise. */
@Composable
fun RcChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    val haptics = LocalHapticFeedback.current
    val fill by animateColorAsState(if (selected) c.selected else c.card, tween(150), label = "chip")
    val ink by animateColorAsState(if (selected) c.onSelected else c.textPrimary, tween(150), label = "chipText")
    Box(
        modifier = modifier
            .rcPressScale(press)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(fill)
            .selectable(selected = selected, interactionSource = press.source, indication = ripple(), role = Role.RadioButton, onClick = {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            })
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Equal segments on a card track, the chosen one raised: the shape of Settings' theme control. The raised thumb
 * slides to a new choice on a spring, with a tick.
 */
@Composable
fun RcSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card),
    ) {
        val each = maxWidth / options.size.coerceAtLeast(1)
        val x by animateDpAsState(each * selected.coerceAtLeast(0), spring(dampingRatio = 0.8f, stiffness = 500f), label = "thumb")
        if (selected in options.indices) {
            Box(Modifier.offset(x = x).width(each).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(c.segment))
        }
        Row(Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                val ink by animateColorAsState(if (on) c.onSegment else c.textSecondary, tween(150), label = "segText")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = {
                            if (!on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(i)
                        })
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Two choices, keep and go, side by side. [danger] makes the go button red; otherwise it is ink. */
@Composable
fun RcConfirmDialog(
    title: String,
    text: String,
    keepText: String,
    goText: String,
    onKeep: () -> Unit,
    onGo: () -> Unit,
    danger: Boolean = true,
) {
    Dialog(onDismissRequest = onKeep) {
        ConfirmCard(title, text, keepText, goText, onKeep, onGo, danger)
    }
}

@Composable
private fun ConfirmCard(
    title: String,
    text: String,
    keepText: String,
    goText: String,
    onKeep: () -> Unit,
    onGo: () -> Unit,
    danger: Boolean,
) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.sheet)
            .then(if (danger) Modifier.drawBehind { drawRect(Brush.verticalGradient(0f to c.dangerWash, 0.55f to Color.Transparent)) } else Modifier)
            .border(BorderStroke(1.dp, c.border), shape)
            .padding(24.dp),
    ) {
        // The words scroll when large text or a landscape phone leaves too little height; the buttons always show
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Spacer(Modifier.height(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NightButton(keepText, onKeep, Modifier.weight(1f), true, null, container = c.card, content = c.textPrimary, maxLines = 2, line = c.cardLine)
            NightButton(
                goText, onGo, Modifier.weight(1f), true, null,
                container = if (danger) c.danger else c.ink,
                content = if (danger) c.onDanger else c.onInk,
                maxLines = 2,
                line = if (danger) Color.Transparent else c.inkLine,
            )
        }
    }
}

/**
 * A square that holds one picture. The number sits top left; chosen adds a ring and a check badge. With no
 * picture it shows an empty slot. [onClick] null means it is only shown.
 */
@Composable
fun FrameTile(
    image: ImageBitmap?,
    description: String,
    modifier: Modifier = Modifier,
    number: Int? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val press = rememberRcPress()
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.rcPressScale(press) else Modifier)
            .aspectRatio(1f)
            .clip(shape)
            .background(c.tile)
            .border(BorderStroke(1.dp, c.tileLine), shape)
            .then(if (onClick != null) Modifier.rcClickable(press, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                this.selected = selected
            },
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
        } else {
            val dash = c.textTertiary
            Box(
                Modifier.fillMaxSize().padding(10.dp).drawBehind {
                    drawRoundRect(
                        color = dash,
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                    )
                },
            )
        }
        if (number != null) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 6.dp),
            )
        }
        if (selected) {
            Box(Modifier.fillMaxSize().border(BorderStroke(2.5.dp, c.ring), shape))
            RcCheckBadge(Modifier.align(Alignment.TopEnd).padding(6.dp), size = 22.dp)
        }
    }
}

/** A 48 dp text button, optionally with an icon. [enabled] comes last so neighbours' calls by position still fit. */
@Composable
fun RcTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = RcTheme.colors.textPrimary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val tint = if (enabled) color else color.copy(alpha = 0.4f)
    val press = rememberRcPress()
    Row(
        modifier = modifier
            .rcPressScale(press)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .rcClickable(press, enabled = enabled, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = text
                if (!enabled) disabled()
            }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

/** The bottom of a screen: a hairline above, the screen's side padding, and room for the gesture bar and keyboard. */
@Composable
fun NightFooter(modifier: Modifier = Modifier, line: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val c = RcTheme.colors
    val edge = c.border
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.background)
            .drawBehind { if (line) drawRect(edge, size = Size(size.width, 1.dp.toPx())) }
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(horizontal = RcDimens.ScreenPadding, vertical = 12.dp),
        content = content,
    )
}

@Composable
private fun PreviewBoth(content: @Composable () -> Unit) {
    Column {
        listOf(false, true).forEach { dark ->
            DoomPetTheme(darkTheme = dark) {
                Box(Modifier.fillMaxWidth().background(RcTheme.colors.background).padding(16.dp)) { content() }
            }
        }
    }
}

@Preview(name = "Segmented", widthDp = 360)
@Composable
private fun SegmentedPreview() = PreviewBoth {
    RcSegmented(listOf("Mine", "Built in", "Test"), selected = 1, onSelect = {})
}

@Preview(name = "Frame tiles", widthDp = 360)
@Composable
private fun FrameTilePreview() = PreviewBoth {
    val img = ImageBitmap.imageResource(R.drawable.style_cartoon)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FrameTile(img, "Frame 1", Modifier.weight(1f), number = 1)
        FrameTile(img, "Frame 2, chosen", Modifier.weight(1f), number = 2, selected = true, onClick = {})
        FrameTile(null, "Frame 3, empty", Modifier.weight(1f), number = 3)
    }
}

@Preview(name = "Chips and buttons", widthDp = 360)
@Composable
private fun ChipsPreview() = PreviewBoth {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RcChoiceChip("Light reel", true, {}, Modifier.weight(1f))
            RcChoiceChip("Dark reel", false, {}, Modifier.weight(1f))
        }
        RcAccentButton("Throw", {}, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
        RcAccentButton("Throw", {}, Modifier.fillMaxWidth(), enabled = false)
        RcTextAction("Start over", {})
    }
}

@Preview(name = "Confirm", widthDp = 360)
@Composable
private fun ConfirmPreview() = PreviewBoth {
    ConfirmCard("Delete this scene?", "It goes from this phone. A remake in progress is lost too.", "Keep it", "Delete", {}, {}, danger = true)
}
