package dev.vishnuv.realitycheck.ui.settings

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.RcChevron
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.Manrope
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The full Settings screen, stateless. Permissions arrive as a list so a new permission is one more row, and
// the account group is a slot the caller fills. The mockup is `settings` in options/c.js.

@Composable
fun SettingsContent(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    permissions: List<PermissionRow>,
    account: @Composable () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // Market creators this phone hides; the row is there only while it is more than none
    hiddenCreators: Int = 0,
    onClearHidden: () -> Unit = {},
    // The account's market handle, or null for "Not set"; the row opens the join steps
    marketHandle: String? = null,
    onMarketHandle: () -> Unit = {},
    // The DoomPet group: replies not read yet (an orange count, hidden at 0), the chat and the About page
    unreadReplies: Int = 0,
    onTalk: () -> Unit = {},
    onAbout: () -> Unit = {},
) {
    val c = RcTheme.colors
    val context = LocalContext.current
    val pill = LocalProblemPill.current
    var showReads by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .background(c.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .verticalScroll(rememberScrollState())
            .rcContentWidth(),
    ) {
        // The 44 dp bordered square is the look; the 48 dp box around it is the button
        val press = rememberRcPress()
        Box(
            Modifier
                .rcPressScale(press)
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(RcDimens.IconButtonRadius))
                .rcButton(stringResource(R.string.action_back), press = press, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            // Drawn only: the 48 dp box above is the one button TalkBack finds
            Box(
                Modifier
                    .size(RcDimens.IconButtonSize)
                    .clip(RoundedCornerShape(RcDimens.IconButtonRadius))
                    .background(c.background)
                    .border(1.dp, c.border, RoundedCornerShape(RcDimens.IconButtonRadius)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            stringResource(R.string.home_settings),
            style = TextStyle(
                fontFamily = Manrope,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
            ),
            color = c.textPrimary,
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
        )

        Section(stringResource(R.string.settings_theme), first = true) {
            ThemeSegments(themeMode, onThemeMode)
        }
        Section(stringResource(R.string.settings_permissions)) {
            SettingsGroup {
                permissions.forEach { p ->
                    GroupRow(
                        title = p.title,
                        subtitle = p.subtitle,
                        trailing = { if (p.on) OnState() else PillButton(p.action ?: stringResource(R.string.access_turn_on), ink = false, onClick = p.onOpen) },
                        label = p.label,
                        onClick = p.onOpen,
                    )
                }
            }
        }
        Section(stringResource(R.string.settings_account_and_credits)) { account() }
        Section(stringResource(R.string.market_stage_market)) {
            SettingsGroup {
                GroupRow(
                    title = stringResource(R.string.settings_market_handle),
                    subtitle = marketHandle?.let { "@$it" } ?: stringResource(R.string.settings_not_set),
                    trailing = { RcChevron() },
                    onClick = onMarketHandle,
                )
                if (hiddenCreators > 0) {
                    GroupRow(
                        title = stringResource(R.string.settings_hidden_creators),
                        subtitle = hiddenSummary(hiddenCreators),
                        trailing = { PillButton(stringResource(R.string.settings_clear), ink = false, onClick = onClearHidden) },
                    )
                }
            }
        }
        Section(stringResource(R.string.about_settings_group)) {
            SettingsGroup {
                GroupRow(
                    title = stringResource(R.string.about_talk),
                    subtitle = stringResource(R.string.about_talk_sub),
                    leading = { RowIcon(Icons.Outlined.ChatBubbleOutline) },
                    trailing = { if (unreadReplies > 0) UnreadCount(unreadReplies) else RcChevron() },
                    label = if (unreadReplies > 0) stringResource(R.string.about_talk_unread, unreadReplies) else stringResource(R.string.about_talk),
                    onClick = onTalk,
                )
                GroupRow(
                    title = stringResource(R.string.about_rate),
                    leading = { RowIcon(Icons.Outlined.StarOutline) },
                    trailing = { OpenIcon() },
                    onClick = { openStoreListing(context, pill) },
                )
                GroupRow(
                    title = stringResource(R.string.about_share),
                    leading = { RowIcon(Icons.Outlined.Share) },
                    trailing = { OpenIcon() },
                    onClick = { shareDoomPet(context) },
                )
                GroupRow(
                    title = stringResource(R.string.settings_about_doompet),
                    subtitle = stringResource(R.string.about_row_sub),
                    leading = { RowIcon(Icons.Outlined.Info) },
                    trailing = { RcChevron() },
                    onClick = onAbout,
                )
            }
        }
        Section(stringResource(R.string.about_settings_privacy)) {
            SettingsGroup {
                GroupRow(
                    title = stringResource(R.string.reads_what_doompet_reads),
                    subtitle = stringResource(R.string.settings_and_what_it_never_reads),
                    leading = { RowIcon(Icons.Outlined.Visibility) },
                    trailing = { RcChevron() },
                    label = "${stringResource(R.string.reads_what_doompet_reads)}. ${stringResource(R.string.settings_and_what_it_never_reads)}",
                    onClick = { showReads = true },
                )
                GroupRow(
                    title = stringResource(R.string.settings_privacy_policy),
                    leading = { RowIcon(Icons.Outlined.Description) },
                    trailing = { OpenIcon() },
                    onClick = { openLink(context, PRIVACY_POLICY_URL, pill) },
                )
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(32.dp))
    }
    if (showReads) ReadsSheet(onDismiss = { showReads = false })
}

// 18 dp above each block's label and 10 dp under it; the first sits under the title
@Composable
private fun Section(label: String, first: Boolean = false, content: @Composable () -> Unit) {
    RcSectionLabel(label, Modifier.padding(top = if (first) 22.dp else 18.dp, bottom = 10.dp))
    Box(Modifier.padding(horizontal = RcDimens.ScreenPadding)) { content() }
}

@Composable
internal fun RowIcon(icon: ImageVector) = RowCircle {
    Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(20.dp))
}

@Composable
internal fun OpenIcon() {
    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(20.dp))
}

// The orange count on the Talk row. It pops in once (380 ms spring); with animations off it is just there.
@Composable
private fun UnreadCount(count: Int) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val scale = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f))
    }
    Text(
        count.toString(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = c.onAccent,
        modifier = Modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(RoundedCornerShape(99.dp))
            .background(c.accent)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// System, Light, Dark: three equal segments with an icon each. One ink pill slides to the chosen one, with a tick.
@Composable
private fun ThemeSegments(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val motion = rememberMotionOn()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .padding(horizontal = 2.dp),
    ) {
        val each = maxWidth / ThemeMode.entries.size
        val x by animateDpAsState(each * selected.ordinal, if (motion) spring(dampingRatio = 0.8f, stiffness = 500f) else snap(), label = "themeThumb")
        // The pill, inset as each segment insets it
        Box(
            Modifier
                .offset(x = x)
                .width(each)
                .fillMaxHeight()
                .padding(horizontal = 2.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.segment),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                val on = mode == selected
                val (icon, name) = when (mode) {
                    ThemeMode.SYSTEM -> Icons.Outlined.Contrast to stringResource(R.string.settings_system)
                    ThemeMode.LIGHT -> Icons.Outlined.LightMode to stringResource(R.string.settings_light)
                    ThemeMode.DARK -> Icons.Outlined.DarkMode to stringResource(R.string.settings_dark)
                }
                val tint by animateColorAsState(if (on) c.onSegment else c.textSecondary, tween(150), label = "themeTint")
                // The segment fills the bar's height so the whole 52 dp is the target; the pill is inset inside it
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = on, role = Role.RadioButton, onClick = {
                            if (!on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(mode)
                        })
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Text(name, style = MaterialTheme.typography.titleSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    }
                }
            }
        }
    }
}

// ---- Previews: light and dark, Accessibility on and off, a fake account slot, and large text ----

@Composable
private fun PreviewSettings(dark: Boolean, accessibilityOn: Boolean, hidden: Int = 0, unread: Int = 0) {
    DoomPetTheme(darkTheme = dark) {
        SettingsContent(
            themeMode = ThemeMode.SYSTEM,
            onThemeMode = {},
            permissions = listOf(
                accessibilityRow(accessibilityOn, stringResource(R.string.scene_carousel_cat)) {},
                PermissionRow(stringResource(R.string.settings_notifications), stringResource(R.string.settings_tells_you_when_a_scene), on = false) {},
            ),
            account = {
                SettingsGroup {
                    GroupRow(title = stringResource(R.string.account_section_signed_in_with_google), subtitle = stringResource(R.string.settings_sample_email), trailing = { RcChevron() }, onClick = {})
                    GroupRow(title = stringResource(R.string.settings_12_credits), subtitle = stringResource(R.string.account_section_spent_on_our_ai_scenes), trailing = { PillButton(stringResource(R.string.account_section_buy_credits), ink = true) {} })
                }
            },
            unreadReplies = unread,
            onBack = {},
            hiddenCreators = hidden,
        )
    }
}

@Preview(name = "Light, accessibility on", widthDp = 360, heightDp = 900)
@Composable
private fun LightOn() = PreviewSettings(dark = false, accessibilityOn = true)

@Preview(name = "Light, accessibility off", widthDp = 360, heightDp = 900)
@Composable
private fun LightOff() = PreviewSettings(dark = false, accessibilityOn = false)

@Preview(name = "Dark, accessibility on", widthDp = 360, heightDp = 900)
@Composable
private fun DarkOn() = PreviewSettings(dark = true, accessibilityOn = true)

@Preview(name = "Dark, accessibility off", widthDp = 360, heightDp = 900)
@Composable
private fun DarkOff() = PreviewSettings(dark = true, accessibilityOn = false)

@Preview(name = "Light, creators hidden", widthDp = 360, heightDp = 900)
@Composable
private fun LightHidden() = PreviewSettings(dark = false, accessibilityOn = true, hidden = 2)

@Preview(name = "Dark, creators hidden", widthDp = 360, heightDp = 900)
@Composable
private fun DarkHidden() = PreviewSettings(dark = true, accessibilityOn = true, hidden = 1)

@Preview(name = "Light, a reply waiting", widthDp = 360, heightDp = 900)
@Composable
private fun LightUnread() = PreviewSettings(dark = false, accessibilityOn = true, unread = 1)

@Preview(name = "Dark, a reply waiting", widthDp = 360, heightDp = 900)
@Composable
private fun DarkUnread() = PreviewSettings(dark = true, accessibilityOn = true, unread = 2)

@Preview(name = "Large text", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun LargeText() = PreviewSettings(dark = false, accessibilityOn = false)
