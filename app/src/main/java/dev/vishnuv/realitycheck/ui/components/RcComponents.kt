package dev.vishnuv.realitycheck.ui.components

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ripple
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.vishnuv.realitycheck.ui.theme.RcColors
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Geometry measured off the first design mockup (phone width ≈ 390dp)
object RcDimens {
    val ScreenPadding = 20.dp
    val SectionGap = 24.dp
    val ItemGap = 12.dp
    val CardRadius = 24.dp
    val RowRadius = 20.dp
    val ButtonHeight = 56.dp
    val ButtonRadius = 18.dp
    val IconButtonSize = 44.dp
    val IconButtonRadius = 14.dp
    val RowIconCircle = 40.dp

    // Widest a screen's content gets; on tablets and desktops cards and charts center instead of stretching
    val MaxContentWidth = 640.dp
}

val RcCardShape = RoundedCornerShape(RcDimens.CardRadius)
val RcRowShape = RoundedCornerShape(RcDimens.RowRadius)

// A button made of other composables, as one node that says what it does. Compose reports Role.Button as a
// button (android.widget.Button) only on a node with no children, so the children's own semantics are
// replaced by the label. With [press], the ripple shares the control's press, so rcPressScale (first in the
// chain) shrinks the whole control.
fun Modifier.rcButton(label: String, enabled: Boolean = true, press: RcPress? = null, onClick: () -> Unit): Modifier =
    (if (press != null) clickable(press.source, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
    else clickable(enabled = enabled, role = Role.Button, onClick = onClick))
        .clearAndSetSemantics {
            contentDescription = label
            if (!enabled) disabled()
        }

/** A plain clickable that shrinks with [press] (put [rcPressScale] first in the chain). */
fun Modifier.rcClickable(press: RcPress, enabled: Boolean = true, role: Role? = Role.Button, onClickLabel: String? = null, onClick: () -> Unit): Modifier =
    clickable(press.source, ripple(), enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)

/**
 * Dark's card edge: a warm hairline and a faint light across the top. Nothing in light, where a card is a tint of
 * the page. Put it right after the card's background.
 */
fun Modifier.rcEdge(c: RcColors, shape: Shape): Modifier =
    if (c.cardLine.alpha == 0f) this
    else this
        .drawBehind { drawRect(Brush.verticalGradient(0f to c.cardGlow, 0.4f to Color.Transparent)) }
        .border(1.dp, c.cardLine, shape)

/** A 1 dp line in [line], or nothing when it is transparent (light's buttons have none). */
fun Modifier.rcLine(line: Color, shape: Shape): Modifier = if (line.alpha == 0f) this else border(1.dp, line, shape)

/** Centers content no wider than [RcDimens.MaxContentWidth]. Put it after any scroll modifier so the margins still scroll. */
fun Modifier.rcContentWidth(): Modifier = fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = RcDimens.MaxContentWidth)
    .fillMaxWidth()

/** Rounded-square toolbar button: the menu, back and close buttons in the reference. */
@Composable
fun RcIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = RcTheme.colors.background,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .rcPressScale(press)
            .size(RcDimens.IconButtonSize)
            .clip(RoundedCornerShape(RcDimens.IconButtonRadius))
            .background(container)
            .border(1.dp, c.border, RoundedCornerShape(RcDimens.IconButtonRadius))
            .then(if (contentDescription != null) Modifier.rcButton(contentDescription, press = press, onClick = onClick) else Modifier.rcClickable(press, onClick = onClick)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = c.textPrimary, modifier = Modifier.size(20.dp))
    }
}

/** Centered title with optional rounded-square buttons on either side ("Change photo", "Language"). */
@Composable
fun RcTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp)
            .heightIn(min = RcDimens.IconButtonSize),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { navigation?.invoke() }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = RcTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = RcDimens.IconButtonSize + 12.dp)
        )
        Box(Modifier.align(Alignment.CenterEnd)) { action?.invoke() }
    }
}

/** Large left-aligned screen heading ("Welcome home", "Settings"). */
@Composable
fun RcLargeTitle(text: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(horizontal = RcDimens.ScreenPadding)) {
        Text(text, style = MaterialTheme.typography.displaySmall, color = RcTheme.colors.textPrimary)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textSecondary)
        }
    }
}

/** Small gray label above a group ("Shortcuts", "Devices"), with an optional trailing slot. */
@Composable
fun RcSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = RcDimens.ScreenPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = RcTheme.colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/** Soft light-gray grouped card. */
@Composable
fun RcCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.rcPressScale(press) else Modifier)
            .clip(RcCardShape)
            .background(c.card)
            .rcEdge(c, RcCardShape)
            .then(if (onClick != null) Modifier.rcClickable(press, role = null, onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/** Charcoal feature card (CCTV / Security tiles, the profile card). */
@Composable
fun RcInkCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.rcPressScale(press) else Modifier)
            .clip(RcCardShape)
            .background(c.ink)
            .rcLine(c.inkLine, RcCardShape)
            .then(if (onClick != null) Modifier.rcClickable(press, role = null, onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/** Circle that holds a row's leading icon. [onInk] picks the variant for charcoal cards. */
@Composable
fun RcIconCircle(
    modifier: Modifier = Modifier,
    size: Dp = RcDimens.RowIconCircle,
    onInk: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = RcTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (onInk) c.inkRaised else c.cardRaised),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * Settings-style row on a light-gray card: leading icon circle, title over a gray caption
 * (the reference puts the caption above the value, e.g. "Language / English US"), trailing slot.
 * Pass [checked] when the row drives a display-only [RcSwitch], so screen readers hear it as a switch.
 */
@Composable
fun RcListRow(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = { RcChevron() },
    checked: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.rcPressScale(press) else Modifier)
            .clip(RcRowShape)
            .background(c.card)
            .rcEdge(c, RcRowShape)
            .then(
                when {
                    onClick == null -> Modifier
                    checked != null -> Modifier.toggleable(value = checked, interactionSource = press.source, indication = ripple(), role = Role.Switch, onValueChange = { on ->
                        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                        onClick()
                    })
                    else -> Modifier.rcClickable(press, role = null, onClick = onClick)
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            if (overline != null) {
                Text(overline, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1)
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun RcChevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = RcTheme.colors.textPrimary,
        modifier = Modifier.size(20.dp)
    )
}

/** Full-width charcoal button ("Save"). */
@Composable
fun RcPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = RcTheme.colors
    RcButtonBase(text, onClick, modifier, enabled, icon, container = c.ink, content = c.onInk, line = c.inkLine)
}

/** Light-gray button ("Delete photo", "Make photo"). */
@Composable
fun RcSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = RcTheme.colors.textPrimary,
) {
    val c = RcTheme.colors
    RcButtonBase(text, onClick, modifier, enabled, icon, container = c.card, content = contentColor, line = c.cardLine)
}

@Composable
private fun RcButtonBase(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    container: Color,
    content: Color,
    line: Color,
) {
    val press = rememberRcPress()
    Row(
        modifier = modifier
            .rcPressScale(press)
            .height(RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .rcLine(line, RoundedCornerShape(RcDimens.ButtonRadius))
            .rcButton(text, enabled = enabled, press = press, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}

/** Small outlined pill, the selected tab of the reference's segmented control ("Added"). */
@Composable
fun RcPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.rcPressScale(press) else Modifier)
            .clip(CircleShape)
            .then(if (selected) Modifier.border(1.dp, c.textTertiary, CircleShape) else Modifier)
            .then(if (onClick != null) Modifier.rcClickable(press, role = null, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) c.textPrimary else c.textSecondary
        )
    }
}

/**
 * Pill switch from the reference: the on colour fills the track from the knob's side as the knob springs across,
 * and the knob carries a check or a cross that swaps with a small bounce (owner's pick, 2026-11-10). [onInk] flips
 * colours for use on charcoal cards. A tap here plays Android's toggle haptic; a row that drives a display-only
 * switch plays it itself (RcListRow).
 */
@Composable
fun RcSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    onInk: Boolean = false,
) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val trackOn = if (onInk) c.onInk else c.switchOn
    val trackOff = if (onInk) c.inkRaised else c.switchTrackOff
    val knobOn = if (onInk) c.ink else c.switchKnobOn
    val knob by animateColorAsState(if (checked) knobOn else if (onInk) c.cardRaised else c.switchKnobOff, label = "knob")
    val offset by animateDpAsState(if (checked) 20.dp else 0.dp, RcMotion.bouncy(), label = "knobOffset")
    val fill by animateFloatAsState(if (checked) 1f else 0f, RcMotion.settle(), label = "fill")
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(trackOff)
                // Grows from the left, where the knob starts; its ends stay round
                val w = size.width * fill.coerceIn(0f, 1f)
                if (w > 0f) drawRoundRect(trackOn, size = Size(w, size.height), cornerRadius = CornerRadius(minOf(size.height, w) / 2f))
            }
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Switch,
                        onValueChange = { on ->
                            haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                            onCheckedChange(on)
                        }
                    )
                } else Modifier
            )
            .padding(3.dp)
    ) {
        Box(
            Modifier
                .offset(x = offset)
                .size(22.dp)
                .shadow(if (checked) 0.dp else 1.dp, CircleShape)
                .background(knob, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = checked,
                transitionSpec = { (scaleIn(RcMotion.bouncy<Float>(), initialScale = 0.4f) + fadeIn(tween(120))) togetherWith fadeOut(tween(90)) },
                label = "knobIcon",
            ) { on ->
                Icon(
                    if (on) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    tint = if (on) trackOn else c.textSecondary,
                    modifier = Modifier.size(if (on) 14.dp else 12.dp),
                )
            }
        }
    }
}

/** Round check badge that marks the chosen avatar / list item: ink in light, the orange in dark. */
@Composable
fun RcCheckBadge(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val c = RcTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .background(c.badge, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onBadge, modifier = Modifier.size(size * 0.6f))
    }
}

/** Radio from the language list: empty ring, or a filled check badge when selected. */
@Composable
fun RcRadio(selected: Boolean, modifier: Modifier = Modifier) {
    if (selected) {
        RcCheckBadge(modifier)
    } else {
        Box(modifier.size(24.dp).border(1.5.dp, RcTheme.colors.textTertiary, CircleShape))
    }
}

/** Light-gray pill search field. */
@Composable
fun RcSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .rcEdge(c, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.textPrimary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.rc_components_clear_search),
                tint = c.textSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable { onValueChange("") }
            )
        }
    }
}

/** Thin progress track used on cards to show usage against a limit. */
@Composable
fun RcProgressBar(progress: Float, modifier: Modifier = Modifier, onInk: Boolean = false) {
    val c = RcTheme.colors
    val fill = if (onInk) c.onInk else c.slider
    val track = if (onInk) c.inkRaised else c.switchTrackOff
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(track)
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(CircleShape)
                .background(fill)
        )
    }
}

/**
 * Rounded white dialog with the reference's button language: charcoal confirm button,
 * light-gray dismiss button, side by side. [content] sits in a scrolling column with the title, so it must not
 * hold a lazy list.
 */
@Composable
fun RcDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    onDismiss: () -> Unit = onDismissRequest,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = RcTheme.colors
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(if (c.isDark) c.sheet else c.background)
                .border(BorderStroke(1.dp, c.border), RoundedCornerShape(28.dp))
                .padding(24.dp)
        ) {
            // The words scroll when large text or a landscape phone leaves too little height; the buttons always show
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                if (content != null) {
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dismissText != null) {
                    RcSecondaryButton(dismissText, onDismiss, Modifier.weight(1f))
                }
                RcPrimaryButton(confirmText, onConfirm, Modifier.weight(1f))
            }
        }
    }
}
