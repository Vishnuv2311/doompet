package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.ui.components.rcShimmer
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.OFFLINE_COPY
import dev.vishnuv.realitycheck.market.stageAt
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.theme.RcColors
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The tray's parts: tiles, chips, the notices. Every tile is a still from Market.still (never a playing scene).

// A tile's picture is the stage's 94 dp victim on a 102 dp preview (the mockup's tile)
private val TILE_PREVIEW_H = 102.dp
internal val TILE_VICTIM = 94.dp
private val TILE_VICTIM_BOTTOM = 3.dp
private const val PRESS_SCALE = 0.965f

// What a listing shows at one stage, kept while the next stage's picture loads so a tile never blinks empty. The
// picture is asked for again when the listing, its revision, the stage or the size changes; a failure keeps what
// there is (a tile with no picture just shows its light).
@Composable
internal fun rememberStill(
    listing: Listing,
    stage: Int,
    px: Int,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    // A picture already in memory, of any size, drawn at once while the right size comes (no empty first frame)
    peek: (Listing, Int) -> ImageBitmap? = { _, _ -> null },
    // Set false once the first answer came, picture or not: the tile's placeholder goes then
    waiting: MutableState<Boolean>? = null,
): MutableState<ImageBitmap?> {
    val image = remember(listing.id, listing.revision) { mutableStateOf(peek(listing, stage)) }
    LaunchedEffect(listing.id, listing.revision, stage, px) {
        load(listing, stage, px)?.let { image.value = it }
        waiting?.value = false
    }
    return image
}

// A waiting shape's colour and the light that sweeps across it. On a phone 7% (5% in light) over the tile's light
// read as an empty tile and the sweep didn't show at all. In light the sweep is white, as skeletons there usually are.
internal fun waitingShape(c: RcColors): Color = c.textPrimary.copy(alpha = if (c.isDark) 0.30f else 0.20f)
internal fun waitingSweep(c: RcColors): Color = if (c.isDark) c.textPrimary.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.95f)

// The tile's picture before it comes: a soft shape where the victim stands, with a light sweeping across it
@Composable
internal fun TilePlaceholder(modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Box(
        modifier
            .size(TILE_VICTIM * 0.62f)
            .clip(RoundedCornerShape(28.dp))
            .rcShimmer(waitingShape(c), waitingSweep(c)),
    )
}

// A tile while the market loads: its frame, the placeholder and two short lines where the name goes
@Composable
internal fun SkeletonTile(modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val line = waitingShape(c)
    val light = waitingSweep(c)
    Column(modifier.clip(shape).background(c.background).border(1.dp, c.tileLine, shape).clearAndSetSemantics { }) {
        Box(Modifier.fillMaxWidth().height(TILE_PREVIEW_H), contentAlignment = Alignment.BottomCenter) {
            TilePlaceholder(Modifier.padding(bottom = TILE_VICTIM_BOTTOM + 8.dp))
        }
        Column(Modifier.padding(start = 8.dp, top = 7.dp, end = 8.dp, bottom = 10.dp)) {
            Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(5.dp)).rcShimmer(line, light))
            Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(5.dp)).rcShimmer(line, light))
        }
    }
}

// One listing in the tray. The orange edge marks the one on the stage, the ink edge with a check the one in use.
@Composable
internal fun MarketTile(
    listing: Listing,
    count: Int,
    limit: Int,
    selected: Boolean,
    inUse: Boolean,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    peek: (Listing, Int) -> ImageBitmap? = { _, _ -> null },
    // Before onClick: the tile's picture and where it is drawn, so it can fly to the stage
    onLaunch: (ImageBitmap, LayoutCoordinates) -> Unit = { _, _ -> },
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val shape = RoundedCornerShape(18.dp)
    // Where the picture sits, kept outside state: only a tap reads it
    val picture = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val dead = count >= limit.coerceAtLeast(1)
    val px = with(density) { TILE_VICTIM.roundToPx() }
    val waiting = remember(listing.id, listing.revision) { mutableStateOf(true) }
    val image by rememberStill(listing, listing.stageAt(count, limit), px, load, peek, waiting)
    val stops = remember(c, dead) { spotlight(if (dead) c.stageCold else c.stagePool, c.background, c.isDark) }
    val petPx = with(density) { TILE_VICTIM.toPx() }
    val petYPx = with(density) { (TILE_PREVIEW_H - TILE_VICTIM_BOTTOM - TILE_VICTIM / 2).toPx() }
    // Pressed sinks to 0.965 and springs back with a little overshoot; read in the draw phase only
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) PRESS_SCALE else 1f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "tilePress",
    )
    val edge = when {
        selected -> c.accent
        inUse -> c.textPrimary
        else -> c.tileLine
    }
    val label = "${listing.name}, by @${listing.handle}" + if (inUse) stringResource(R.string.market_tiles_in_use) else ""
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(c.background)
            .border(if (selected || inUse) 2.5.dp else 1.dp, edge, shape)
            .selectable(selected = selected, interactionSource = source, indication = null, role = Role.Button) {
                val im = image
                val at = picture[0]
                if (im != null && at != null) onLaunch(im, at)
                onClick()
            }
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = selected
            },
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TILE_PREVIEW_H)
                    .drawBehind {
                        val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, dead))
                        drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = spotRadius(petPx, size.width, c.isDark)))
                    },
            ) {
                // A placeholder until the first answer; the picture fades in over 260 ms
                if (image == null && waiting.value) TilePlaceholder(Modifier.align(Alignment.BottomCenter).padding(bottom = TILE_VICTIM_BOTTOM + 8.dp))
                androidx.compose.animation.AnimatedVisibility(
                    visible = image != null,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(260)),
                    exit = ExitTransition.None,
                ) {
                    val im = image ?: return@AnimatedVisibility
                    Image(
                        im,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(bottom = TILE_VICTIM_BOTTOM)
                            .size(TILE_VICTIM)
                            .onPlaced { picture[0] = it },
                    )
                }
            }
            Text(
                listing.name,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold),
                color = c.textPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, top = 5.dp, end = 8.dp, bottom = 8.dp),
            )
        }
        if (inUse) RcCheckBadge(Modifier.align(Alignment.TopStart).padding(6.dp), size = 22.dp)
    }
}

internal class MarketChip(val id: String, val label: String)

// A collection's name over its tiles in the tray
@Composable
internal fun SectionTitle(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = RcTheme.colors.textPrimary,
        maxLines = 1,
        modifier = modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
    )
}

// All, then the styles. The chosen one is ink; the rest sit raised on the tray.
@Composable
internal fun MarketChips(chips: List<MarketChip>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = RcDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            val on = chip.id == selected
            // 44 dp to touch, 36 dp to see
            Box(
                Modifier
                    .height(44.dp)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(chip.id) }),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(if (on) c.selected else c.cardRaised)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        chip.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = if (on) c.onSelected else c.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// The list's end, and the door to making one
@Composable
internal fun ListEnd(onMake: () -> Unit, modifier: Modifier = Modifier) {
    Notice(
        title = stringResource(R.string.market_tiles_that_s_all_of_them),
        body = stringResource(R.string.market_tiles_a_person_checks_every_scene),
        modifier = modifier,
    ) { RcTextAction(stringResource(R.string.app_limit_make_your_own), onMake, icon = Icons.Rounded.Add) }
}

// Nothing to show yet
@Composable
internal fun EmptyNotice(onMake: () -> Unit, modifier: Modifier = Modifier) {
    Notice(
        title = stringResource(R.string.market_tiles_nothing_here_yet),
        body = stringResource(R.string.market_tiles_yours_could_be_first),
        modifier = modifier,
    ) { RcTextAction(stringResource(R.string.app_limit_make_your_own), onMake, icon = Icons.Rounded.Add) }
}

@Composable
private fun Notice(title: String, body: String, modifier: Modifier, action: @Composable () -> Unit) {
    val c = RcTheme.colors
    Column(
        modifier.fillMaxWidth().padding(start = 26.dp, top = 26.dp, end = 26.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 5.dp, bottom = 10.dp),
        )
        action()
    }
}

// A problem in the market, where it happened (ProblemLine). The market's offline line comes with its head ("You're
// offline") and mark; onRetry adds Try again (or action). Null text hides it.
@Composable
internal fun MarketProblem(
    text: String?,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    action: String? = null,
    boxed: Boolean = false,
) {
    val offline = text != null && text == OFFLINE_COPY
    ProblemLine(
        text = text,
        modifier = modifier,
        head = if (offline) stringResource(R.string.market_offline_head) else null,
        action = if (onRetry != null) action ?: stringResource(R.string.problem_try_again) else null,
        onAction = onRetry,
        icon = if (offline) ProblemIcon.OFFLINE else ProblemIcon.ALERT,
        boxed = boxed,
    )
}
