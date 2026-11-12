package dev.vishnuv.realitycheck.ui.market

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.MarketChip
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.rcEdge
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The pieces a scene's page uses to ask about the market (owner's picks, 2026-11-11): the chip under the name, the
// pet's bubble, the Share sheet with the market first, and the one-time tip on the Share button.

// The chip under a scene's name: where it stands, and the one thing to do about it. pop: goes up to make it pop
// (the pet's bubble has just shrunk into it).
@Composable
fun MarketChipPill(chip: MarketChip, pop: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val label = when (chip) {
        MarketChip.ONLY_HERE -> stringResource(R.string.market_chip_only_here)
        MarketChip.CHECKING -> stringResource(R.string.submit_copy_checking)
        MarketChip.WAITING -> stringResource(R.string.submit_copy_waiting_for_review)
        MarketChip.LIVE -> stringResource(R.string.submit_copy_in_the_market)
        MarketChip.REFUSED -> stringResource(R.string.submit_copy_not_accepted_2)
        MarketChip.TAKEN_OUT -> stringResource(R.string.submit_copy_taken_out)
    }
    val action = when (chip) {
        MarketChip.ONLY_HERE -> stringResource(R.string.market_chip_put_in)
        MarketChip.LIVE -> stringResource(R.string.market_chip_see_it)
        MarketChip.REFUSED, MarketChip.TAKEN_OUT -> stringResource(R.string.market_chip_see_why)
        MarketChip.CHECKING, MarketChip.WAITING -> null
    }
    val bad = chip == MarketChip.REFUSED || chip == MarketChip.TAKEN_OUT
    val scale = remember { Animatable(1f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(pop) {
        if (pop == 0 || !motion) return@LaunchedEffect
        ring.snapTo(1f)
        scale.animateTo(1.12f, tween(120, easing = FastOutSlowInEasing))
        scale.animateTo(1f, RcMotion.bouncy())
        ring.animateTo(0f, tween(700))
    }
    val shape = RoundedCornerShape(16.dp)
    val press = rememberRcPress()
    Row(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .rcPressScale(press)
            .height(32.dp)
            .clip(shape)
            .background(c.card)
            .rcEdge(c, shape)
            .border(2.dp, c.accent.copy(alpha = ring.value), shape)
            .rcButton(listOfNotNull(label, action).joinToString(", "), press = press, onClick = onClick)
            .padding(start = 10.dp, end = if (action != null) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        when (chip) {
            MarketChip.LIVE -> Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(15.dp))
            MarketChip.CHECKING, MarketChip.WAITING -> BreathingDot(c.accent, motion)
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(if (bad) c.danger else c.accent))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (bad) c.danger else c.textPrimary,
            maxLines = 1,
        )
        if (action != null) {
            Text("·", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
            Text(action, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.accentText, maxLines = 1)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.accentText, modifier = Modifier.size(16.dp))
        }
    }
}

// The dot of a scene a person is looking at: it breathes, or holds still with animations off
@Composable
private fun BreathingDot(color: Color, motion: Boolean) {
    val alpha = if (motion) {
        val t = rememberInfiniteTransition(label = "breathe")
        val a by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "dot")
        a
    } else 1f
    Box(Modifier.size(8.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(color))
}

// The pet's question, over the stage by its head. Grows out of the pet; its tail points down at it.
@Composable
fun PetAskBubble(visible: Boolean, onNo: () -> Unit, onYes: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (motion) scaleIn(RcMotion.bouncy(), initialScale = 0.3f, transformOrigin = TransformOrigin(0.15f, 1f)) + fadeIn(tween(140)) else EnterTransition.None,
        exit = if (motion) fadeOut(tween(160)) else ExitTransition.None,
    ) {
        val shape = RoundedCornerShape(20.dp)
        // Light has no edge line, so a soft shadow lifts the bubble off the stage's light
        val lift = if (c.isDark) Modifier else Modifier.shadow(8.dp, shape, ambientColor = BUBBLE_SHADOW, spotColor = BUBBLE_SHADOW)
        Box {
            // The tail, under the body so only its point shows below
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 26.dp, y = 7.dp)
                    .size(16.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(c.cardRaised),
            )
            Column(
                Modifier
                    .width(BUBBLE_WIDTH_DP.dp)
                    .then(lift)
                    .clip(shape)
                    .background(c.cardRaised)
                    .rcEdge(c, shape)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            ) {
                Text(stringResource(R.string.market_ask_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.textPrimary)
                Text(
                    stringResource(R.string.market_ask_body),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BubbleButton(stringResource(R.string.market_ask_not_now), accent = false, onNo, Modifier.weight(1f))
                    BubbleButton(stringResource(R.string.market_ask_yes), accent = true, onYes, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BubbleButton(label: String, accent: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier
            .rcPressScale(press)
            .height(38.dp)
            .clip(shape)
            .then(if (accent) Modifier.background(c.accent) else Modifier.border(1.5.dp, c.border, shape))
            .rcButton(label, press = press, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = if (accent) c.onAccent else c.textSecondary,
            maxLines = 1,
        )
    }
}

// Share: the market first when the scene can go there, then the file, then a copy on the phone
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneShareSheet(name: String, market: Boolean, onMarket: () -> Unit, onSendFile: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        ShareContent(name, market, onMarket, onSendFile, onSave)
    }
}

@Composable
internal fun ShareContent(name: String, market: Boolean, onMarket: () -> Unit, onSendFile: () -> Unit, onSave: () -> Unit) {
    val c = RcTheme.colors
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        Text(stringResource(R.string.market_share_title, name), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, maxLines = 2)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (market) ShareTile(stringResource(R.string.scene_market_section_put_in_the_market), Icons.Rounded.Storefront, accent = true, onMarket, Modifier.weight(1f))
            ShareTile(stringResource(R.string.market_share_send_file), Icons.Rounded.Share, accent = false, onSendFile, Modifier.weight(1f))
            ShareTile(stringResource(R.string.scene_save_to_phone), Icons.Rounded.Download, accent = false, onSave, Modifier.weight(1f))
        }
        if (market) {
            Text(
                stringResource(R.string.market_share_line),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun ShareTile(label: String, icon: ImageVector, accent: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .rcPressScale(press)
            .height(92.dp)
            .clip(shape)
            .background(if (accent) c.accent else c.card)
            .then(if (accent) Modifier else Modifier.rcEdge(c, shape))
            .rcButton(label, press = press, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (accent) c.onAccent else c.textPrimary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (accent) c.onAccent else c.textPrimary,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// The one-time tip under the Share button: what's new, and Got it. Its arrow points up at the button, arrowEnd in
// from the tip's end.
@Composable
fun MarketTip(visible: Boolean, arrowEnd: androidx.compose.ui.unit.Dp, onOk: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val bob = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (!visible || !motion) return@LaunchedEffect
        repeat(2) {
            bob.animateTo(4f, tween(300, delayMillis = 300, easing = FastOutSlowInEasing))
            bob.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (motion) slideInVertically(RcMotion.settle()) { -it / 6 } + fadeIn(tween(160)) else EnterTransition.None,
        exit = if (motion) fadeOut(tween(160)) else ExitTransition.None,
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.graphicsLayer { translationY = bob.value * density }) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = arrowEnd)
                    .offset(y = (-6).dp)
                    .size(14.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.inverse),
            )
            Column(
                Modifier
                    .width(TIP_WIDTH_DP.dp)
                    .clip(shape)
                    .background(c.inverse)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
            ) {
                Text(stringResource(R.string.market_tip_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.onInverse)
                Text(stringResource(R.string.market_tip_body), style = MaterialTheme.typography.labelMedium, color = c.onInverse.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp, end = 4.dp))
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) {
                    BubbleButton(stringResource(R.string.market_tip_ok), accent = true, onOk, Modifier.width(88.dp))
                }
            }
        }
    }
}

internal const val BUBBLE_WIDTH_DP = 228
private val BUBBLE_SHADOW = Color(0x26000000)
private const val TIP_WIDTH_DP = 236

// ---- Previews ----

@Preview(name = "Market chips, dark", widthDp = 360)
@Composable
private fun ChipsDark() = DoomPetTheme(darkTheme = true) {
    Column(Modifier.background(RcTheme.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MarketChip.entries.forEach { MarketChipPill(it, pop = 0, onClick = {}) }
    }
}

@Preview(name = "Pet bubble and tip, light", widthDp = 360)
@Composable
private fun BubbleLight() = DoomPetTheme(darkTheme = false) {
    Column(Modifier.background(RcTheme.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        PetAskBubble(visible = true, onNo = {}, onYes = {})
        MarketTip(visible = true, arrowEnd = 16.dp, onOk = {})
    }
}

@Preview(name = "Share sheet, dark", widthDp = 360)
@Composable
private fun ShareDark() = DoomPetTheme(darkTheme = true) {
    Box(Modifier.background(RcTheme.colors.sheet)) { ShareContent("Soaked kitten", market = true, onMarket = {}, onSendFile = {}, onSave = {}) }
}
