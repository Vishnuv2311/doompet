package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalDensity
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.market.stageAt
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt

// The market's stage: the selected listing's victim in the spotlight, 430 dp tall at rest. Scrolling the tray
// shrinks it (fraction 0 to 1) to 136 dp with the victim 240 dp to 80 dp, the widget's real size, moved to the
// right. The victim is one scene box of fixed size that is scaled and moved, so a scene is never made again as it
// shrinks. Only the picture and the live scene live here; nothing else on the market moves.

internal const val STAGE_MIN_DP = 136
internal const val COLLAPSE_DP = STAGE_FULL_DP - STAGE_MIN_DP
// The collapsed victim is a third of its size: 240 dp down to 80 dp
private const val COLLAPSED_SCALE = 80f / VICTIM_DP
// While it shrinks it moves down 52 dp and 150 dp to the right, as in the mockup
private const val COLLAPSED_DROP_DP = 52
private const val COLLAPSED_SHIFT_DP = 150
private val NO_SCENE: suspend (Int) -> PreparedScene? = { null }

@Composable
internal fun MarketStage(
    fraction: () -> Float,
    listing: Listing?,
    state: MarketUiState,
    count: Int,
    limit: Int,
    // Out of the foreground: nothing plays and no scene is held
    paused: Boolean,
    animate: Boolean,
    load: suspend (Listing, Int, Int) -> androidx.compose.ui.graphics.ImageBitmap?,
    peek: (Listing, Int) -> androidx.compose.ui.graphics.ImageBitmap?,
    prepare: suspend (String, Int) -> PreparedScene?,
    onOpen: () -> Unit,
    onThrow: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // The live scene is on the stage, so a throw made while it was coming can land now
    onReady: () -> Unit = {},
    // A tile's picture flying to the stage; the live scene waits until it has landed
    flight: VictimFlight? = null,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density)
    // The stage runs a try-out day (at most 30 reels); the top bar keeps today's real count and limit
    val stageLimit = previewLimit(limit)
    val dead = state.stageCount >= stageLimit
    // Throw one leaves the tree once it has faded out, so neither a tap nor TalkBack can reach it
    val canThrow by remember(fraction) { derivedStateOf { fraction() < 0.3f } }
    val localId = state.stageLocalId
    // The live scene has made its first view; until then the picture stands in
    var liveReady by remember(localId, paused) { mutableStateOf(false) }
    LaunchedEffect(liveReady) { if (liveReady) onReady() }

    Box(
        modifier
            .fillMaxWidth()
            .background(c.background)
            .clipToBounds()
            .layout { measurable, constraints ->
                val h = topInset + (STAGE_FULL_DP - COLLAPSE_DP * fraction().coerceIn(0f, 1f)).dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                layout(constraints.maxWidth, h) { placeable.place(0, 0) }
            },
    ) {
        // The scene box, always 430 dp tall and bottom-aligned, scaled about the victim's feet
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .requiredHeight(STAGE_FULL_DP.dp)
                .graphicsLayer {
                    val p = fraction().coerceIn(0f, 1f)
                    val s = 1f - p * (1f - COLLAPSED_SCALE)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, (STAGE_FULL_DP - VICTIM_BOTTOM_DP) / STAGE_FULL_DP.toFloat())
                    translationX = p * COLLAPSED_SHIFT_DP.dp.toPx()
                    translationY = p * COLLAPSED_DROP_DP.dp.toPx()
                },
        ) {
            if (!paused) {
                // A new pack builds a new player; a scene is never swapped inside one
                key(localId) {
                    val prepareScene: suspend (Int) -> PreparedScene? = if (localId == null) {
                        NO_SCENE
                    } else {
                        remember(localId) {
                            { px: Int -> prepare(localId, px)?.also { liveReady = true } }
                        }
                    }
                    Stage(
                        prepare = prepareScene,
                        count = state.stageCount,
                        limit = stageLimit,
                        dead = dead,
                        description = "",
                        petY = (STAGE_FULL_DP - VICTIM_BOTTOM_DP - VICTIM_DP / 2).dp,
                        petSize = VICTIM_DP.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(STAGE_FULL_DP.dp)
                            .graphicsLayer { alpha = if (flight?.current != null) 0f else 1f },
                        edge = c.background,
                        everyRiseHits = true,
                    )
                }
            }
            WalkOnVictim(
                listing = listing,
                stage = listing?.stageAt(state.stageCount, stageLimit) ?: 0,
                shownLive = liveReady && !paused,
                animate = animate,
                load = load,
                peek = peek,
                modifier = Modifier.fillMaxWidth().height(STAGE_FULL_DP.dp),
                flight = flight,
            )
            if (state.downloading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (VICTIM_BOTTOM_DP + VICTIM_DP - 24).dp)
                        .offset(x = 104.dp)
                        .size(20.dp)
                        .clearAndSetSemantics { contentDescription = str(R.string.market_scene_getting_the_scene) },
                    color = c.textPrimary,
                    trackColor = c.textTertiary,
                    strokeWidth = 2.dp,
                )
            }
            if (listing != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = VICTIM_BOTTOM_DP.dp)
                        .size(VICTIM_DP.dp)
                        .rcButton(stringResource(R.string.market_stage_open_its_page, listing.name), onClick = onOpen),
                )
            }
        }

        // Back, the title and today's count
        Row(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack)
            Text(stringResource(R.string.market_stage_market), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
            val line = remember(count, limit, c.textPrimary) {
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.textPrimary)) { append(count.toString()) }
                    append(" of $limit reels\ntoday")
                }
            }
            Text(
                line,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                textAlign = TextAlign.End,
                modifier = Modifier.graphicsLayer { alpha = (1f - 3f * fraction()).coerceIn(0f, 1f) },
            )
        }

        if (listing != null) {
            // The name, who made it and in what style; the chevron says it opens the scene's page
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, bottom = 12.dp, end = 136.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.market_stage_open_the_scene_s_page), role = Role.Button, onClick = onOpen),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listing.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(16.dp))
                }
                Text(
                    stringResource(R.string.market_stage_by, listing.handle, listing.style.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Once the stage has shrunk, this line covers the "by" line: the victim is as big as it sits on a reel
            Text(
                stringResource(R.string.market_stage_real_size_this_is_how),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = c.accent,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, bottom = 11.dp, end = 100.dp)
                    .graphicsLayer { alpha = ((fraction() - 0.75f) * 4f).coerceIn(0f, 1f) }
                    .background(c.background)
                    .padding(end = 8.dp)
                    .clearAndSetSemantics { },
            )
            // One hit on the stage; today's real count never changes. It fades as the stage shrinks.
            if (canThrow) {
                ThrowOneButton(
                    onThrow,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 12.dp)
                        .graphicsLayer { alpha = (1f - 3f * fraction()).coerceIn(0f, 1f) },
                )
            }
        }
    }
}

// "Throw one": a 40 dp grey pill with a bolt, on the market's stage and on a scene's page
@Composable
internal fun ThrowOneButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Row(
        modifier
            .rcPressScale(press)
            .height(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(c.inverse.copy(alpha = 0.12f))
            .rcButton(stringResource(R.string.market_stage_throw_one), press = press, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(16.dp))
        Text(
            stringResource(R.string.market_stage_throw_one),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = c.textPrimary,
            maxLines = 1,
        )
    }
}
