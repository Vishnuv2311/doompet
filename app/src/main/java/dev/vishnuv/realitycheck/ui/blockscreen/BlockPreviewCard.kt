package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.limits.OPENS_PER_DAY
import dev.vishnuv.realitycheck.limits.OPEN_WAIT_S
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.limits.BlockScreen
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The limit sheet's small phone: the real block screen, composed at a phone's size and scaled down, so the preview is
// what the app shows at its limit. It is a picture only: one tap anywhere opens the block screen full size.

/** The block screen is composed this big, in dp, then drawn [PREVIEW_SCALE] times as big. */
const val PREVIEW_SCREEN_W_DP = 390f
const val PREVIEW_SCREEN_H_DP = 844f

/** The phone in the sheet: 96 dp wide, 9:19.5, so 208 dp high. */
const val PREVIEW_W_DP = 96f
const val PREVIEW_H_DP = PREVIEW_W_DP * 19.5f / 9f
const val PREVIEW_SCALE = PREVIEW_W_DP / PREVIEW_SCREEN_W_DP

/** The pet on the block screen's stage at [PREVIEW_SCREEN_H_DP] (BlockActivity's PET_DP), for sizing its still. */
const val PREVIEW_PET_DP = 200f

private val PhoneShape = RoundedCornerShape(14.dp)

/**
 * The phone-shaped preview. [screen] draws the block screen at [PREVIEW_SCREEN_W_DP] x [PREVIEW_SCREEN_H_DP] dp with
 * the font scale at 1, so the preview has the same proportions at every font setting. Nothing in it can be pressed or
 * read on its own: it is one button, [onClick], with the expand mark top trailing.
 */
@Composable
fun BlockPreviewPhone(onClick: () -> Unit, modifier: Modifier = Modifier, screen: @Composable (Modifier) -> Unit) {
    val c = RcTheme.colors
    val system = LocalDensity.current
    val density = remember(system.density) { Density(system.density, 1f) }
    val press = rememberRcPress()
    Box(
        modifier
            .rcPressScale(press)
            .size(PREVIEW_W_DP.dp, PREVIEW_H_DP.dp)
            .clip(PhoneShape)
            .background(c.background),
    ) {
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(PREVIEW_SCREEN_W_DP.dp, PREVIEW_SCREEN_H_DP.dp)
                .graphicsLayer {
                    scaleX = PREVIEW_SCALE
                    scaleY = PREVIEW_SCALE
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                // The block screen pads for the navigation bar; in here there is none
                .consumeWindowInsets(WindowInsets.systemBars)
                .clearAndSetSemantics {},
        ) {
            CompositionLocalProvider(LocalDensity provides density) { screen(Modifier.fillMaxSize()) }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.OpenInFull, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
        // On top, so the block screen's own buttons never take the tap
        Box(Modifier.matchParentSize().rcButton(stringResource(R.string.block_preview_card_see_the_block_screen_full), press = press, onClick = onClick))
    }
}

/**
 * The block screen as [BlockScreen] draws it at the limit: [design] if there is one, else the pet's stage with
 * [petStill], today's stage as one picture. Open shows its first count, as when the screen opens. Nothing moves: no
 * countdown, no fade and no scene player.
 */
@Composable
fun BlockPreviewScreen(
    app: String,
    limitMinutes: Int,
    design: BlockDesign?,
    photo: ImageBitmap?,
    petStill: ImageBitmap?,
    dead: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        BlockScreen(
            app = app,
            usedMs = limitMinutes * 60_000L,
            limitMinutes = limitMinutes,
            design = design,
            photo = photo,
            opensLeft = OPENS_PER_DAY,
            secondsLeft = OPEN_WAIT_S,
            stage = { m -> StillStage(petStill, dead, m) },
            onClose = {},
            onOpen = {},
            onChangeLimit = {},
            still = true,
        )
    }
}

// The block screen's stage, still: the same spotlight and the pet where BlockActivity's BlockStage puts it
@Composable
private fun StillStage(still: ImageBitmap?, dead: Boolean, modifier: Modifier) {
    val c = RcTheme.colors
    BoxWithConstraints(modifier) {
        val size = minOf(PREVIEW_PET_DP.dp, maxHeight * PET_SHARE)
        val lift = if (dead) size * DEAD_LIFT else 0.dp
        val petY = maxHeight / 2 - lift
        val stops = spotlight(if (dead) c.stageCold else c.stagePool, c.stageEdge, c.isDark)
        Box(
            Modifier.fillMaxSize().drawBehind {
                val petPx = size.toPx()
                val centre = Offset(this.size.width / 2, petY.toPx() + spotDrop(petPx, dead))
                drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = spotRadius(petPx, this.size.width, c.isDark)))
            },
        )
        if (still != null) {
            Image(still, contentDescription = null, modifier = Modifier.offset(x = (maxWidth - size) / 2, y = petY - size / 2).size(size))
        }
    }
}

// As BlockActivity's BlockStage: the pet's share of a short stage, and how far a dead pet is lifted into the light
private const val PET_SHARE = 0.8f
private const val DEAD_LIFT = 0.1f
