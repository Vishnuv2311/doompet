package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.data.AppCount
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.RollingNumber
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.ui.components.RcCardShape
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.share.ShareObituaryButton
import dev.vishnuv.realitycheck.ui.share.obituaryDate
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import java.time.LocalDate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.ui.components.rcEdge
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// The home: the live pet on a full-bleed stage, today's count under it, and the doors to the rest of the
// app on the floor. Dead, the count gives way to the obituary and the stage goes cold.
@Composable
fun NightHome(
    today: Today,
    perApp: List<AppCount>,
    untilMidnight: Long,
    prepare: suspend (Int) -> PreparedScene?,
    onTurnOn: () -> Unit,
    onScenes: () -> Unit,
    onMake: () -> Unit,
    onStats: () -> Unit = {},
    onLimits: () -> Unit = {},
    onSettings: () -> Unit,
    onSetLimit: (Int) -> Unit,
    // The largest the stage draws the scene; frame scenes and the car fill their box, so they get less than a pet
    maxPetDp: Int = PET_MAX_DP,
    victimSize: Int? = null,
    onSetVictimSize: suspend (Int) -> Unit = {},
    onShareObituary: () -> Unit = {},
    sharing: Boolean = false,
    // One card under the count (HomeCards): the notification ask or the widget offer
    card: (@Composable () -> Unit)? = null,
    // The first Home after a day the pet survived (goodMorningDue): it hops and says so; onGreeted once the bubble has gone
    greet: Boolean = false,
    onGreeted: () -> Unit = {},
    // The stage's hop, squash and hiding; MainActivity keeps it, for the pet's flight to Scenes and back
    stageMotion: StageMotion = remember { StageMotion() },
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val motionOn = rememberMotionOn()
    var sizeOpen by rememberSaveable { mutableStateOf(false) }
    var limitOpen by rememberSaveable { mutableStateOf(false) }
    // A saved limit: the pet hops and says the new number (owner's pick, 2026-11-10)
    var deal by remember { mutableStateOf<Deal?>(null) }
    var dealShown by remember { mutableStateOf(false) }
    LaunchedEffect(deal) {
        if (deal == null) return@LaunchedEffect
        delay(DEAL_DELAY_MS)
        if (motionOn) launch { stageMotion.hop() }
        dealShown = true
        delay(DEAL_SHOWN_MS)
        dealShown = false
    }
    // The morning after a good day: the pet hops and says so, then the bubble leaves by itself or at a touch
    // anywhere (owner's pick B, 2026-11-11)
    var greetShown by remember { mutableStateOf(false) }
    val touches = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val haptics = LocalHapticFeedback.current
    val greeted by rememberUpdatedState(onGreeted)
    LaunchedEffect(greet) {
        if (!greet) {
            greetShown = false
            return@LaunchedEffect
        }
        // Not before the pet is on the stage (a cold start draws it late), then a beat after Home has faded in
        withTimeoutOrNull(GREET_WAIT_MS) { snapshotFlow { stageMotion.shown }.first { it } }
        delay(GREET_DELAY_MS)
        if (motionOn) launch { stageMotion.hop() }
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        greetShown = true
        withTimeoutOrNull(GREET_SHOWN_MS) { touches.first() }
        greetShown = false
        delay(GREET_OUT_MS)
        greeted()
    }
    val openLimit = { limitOpen = true }
    // Where the pet goes, from the stage slot's place once it is laid out
    var spot by remember { mutableStateOf<PetSpot?>(null) }
    // Where the obituary card starts, so the light is gone by then
    var floor by remember { mutableFloatStateOf(0f) }
    // Where the stage slot starts: a lifted pet stops there, under the pill
    var slotTop by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier.fillMaxSize().background(c.stageEdge)
            // Seen on the way down and never consumed, so whatever was touched still gets it
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touches.tryEmit(Unit)
                }
            },
    ) {
        val viewport = constraints.maxHeight
        // Scrolls only when even the smallest stage doesn't fit (landscape, very large fonts)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            spot?.let { s ->
                with(density) {
                    // A dead pet lies at the bottom of its box; lifted, it lies in the light, clear of the card
                    val lift = if (today.dead) deadLift(s, slotTop, DEAD_LIFT) else 0f
                    Stage(
                        prepare, today.count, today.limit, today.dead, stageDescription(today),
                        petY = (s.centerY - lift).toDp(), petSize = s.size.toDp(),
                        modifier = Modifier.matchParentSize(),
                        floorY = if (today.dead) (floor + OBITUARY_TOP_DP.dp.toPx()).toDp() else null,
                        motion = stageMotion,
                    )
                }
            }
            HomeLayout(
                viewport = viewport,
                maxPetDp = maxPetDp,
                top = { TopBlock(today, onTurnOn, onSettings) },
                slot = {
                    Box(
                        Modifier.onPlaced { coords ->
                            val maxPet = with(density) { maxPetDp.dp.toPx() }
                            spot = petSpot(coords.positionInParent().y, coords.size.height.toFloat(), viewport.toFloat(), maxPet)
                            floor = coords.positionInParent().y + coords.size.height
                            slotTop = coords.positionInParent().y
                        },
                    )
                },
                below = {
                    Column(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (today.dead) Obituary(today, perApp, untilMidnight, openLimit, onShareObituary, sharing) else Count(today, openLimit)
                        if (victimSize != null) {
                            val sizeLabel = stringResource(R.string.pet_size_home, victimSize)
                            val press = rememberRcPress()
                            Row(
                                Modifier.rcPressScale(press).fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp)
                                    .clip(RoundedCornerShape(16.dp)).background(c.card).rcEdge(c, RoundedCornerShape(16.dp))
                                    .rcButton(sizeLabel, press = press) { sizeOpen = true }.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.pet_size_title), color = c.textPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Text(stringResource(R.string.pet_size_percent, victimSize), color = c.textSecondary, style = MaterialTheme.typography.labelLarge)
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.padding(start = 8.dp).size(20.dp))
                            }
                        }
                        if (card != null) {
                            Spacer(Modifier.height(14.dp))
                            card()
                        }
                    }
                },
                doors = {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))
                            .padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Door(Icons.Outlined.Layers, stringResource(R.string.home_scenes), onScenes, Modifier.weight(1f))
                        Door(Icons.Rounded.Add, stringResource(R.string.home_make), onMake, Modifier.weight(1f))
                        Door(Icons.Outlined.BarChart, stringResource(R.string.home_stats), onStats, Modifier.weight(1f))
                        Door(Icons.Outlined.Timer, stringResource(R.string.home_limits), onLimits, Modifier.weight(1f))
                    }
                },
            )
            // Over the page, so no text covers it
            spot?.let { s ->
                val lift = if (today.dead) deadLift(s, slotTop, DEAD_LIFT) else 0f
                val dealText = deal?.limit?.let { if (it == 1) stringResource(R.string.home_deal_one) else stringResource(R.string.home_deal, it) }
                StageBubble(dealText, dealShown, petTop = s.centerY - lift - s.size / 2, petSize = s.size, modifier = Modifier.matchParentSize())
                StageBubble(stringResource(R.string.home_good_morning), greetShown && !today.dead, petTop = s.centerY - lift - s.size / 2, petSize = s.size, modifier = Modifier.matchParentSize())
            }
        }
    }
    if (sizeOpen && victimSize != null) {
        PetSizeSheet(victimSize, today, prepare, onSetVictimSize, onDismiss = { sizeOpen = false })
    }
    if (limitOpen) {
        LimitSheet(
            today,
            onSet = {
                onSetLimit(it)
                limitOpen = false
                deal = Deal(it, (deal?.id ?: 0) + 1)
            },
            onDismiss = { limitOpen = false },
        )
    }
}

// Top to bottom: the top block, the stage slot, the count or obituary, and the doors on the floor with any
// spare room above them. The slot is sized by stageSlot; when the whole doesn't fit in the viewport the
// layout grows past it and the home scrolls.
@Composable
private fun HomeLayout(
    viewport: Int,
    maxPetDp: Int,
    top: @Composable () -> Unit,
    slot: @Composable () -> Unit,
    below: @Composable () -> Unit,
    doors: @Composable () -> Unit,
) {
    Layout(contents = listOf(top, slot, below, doors)) { (topM, slotM, belowM, doorsM), constraints ->
        val width = constraints.maxWidth
        val wrap = Constraints(minWidth = width, maxWidth = width)
        val topP = topM.first().measure(wrap)
        val belowP = belowM.first().measure(wrap)
        val doorsP = doorsM.first().measure(wrap)
        val gap = BELOW_GAP_DP.dp.roundToPx()
        val slotH = stageSlot(
            viewport, topP.height, belowP.height, doorsP.height, gap,
            maxPet = maxPetDp.dp.roundToPx(), minSlot = PET_MIN_SLOT_DP.dp.roundToPx(),
        )
        val slotP = slotM.first().measure(Constraints.fixed(width, slotH))
        val height = maxOf(viewport, topP.height + slotH + belowP.height + gap + doorsP.height)
        layout(width, height) {
            topP.place(0, 0)
            slotP.place(0, topP.height)
            belowP.place(0, topP.height + slotH)
            doorsP.place(0, height - doorsP.height)
        }
    }
}

@Composable
private fun TopBlock(today: Today, onTurnOn: () -> Unit, onSettings: () -> Unit) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = RcDimens.ScreenPadding, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall, color = c.textPrimary, modifier = Modifier.weight(1f))
            // A bare icon, as in the mockup: the stage is the only thing with a fill up here
            val press = rememberRcPress()
            Box(
                Modifier.rcPressScale(press).size(48.dp).clip(RoundedCornerShape(14.dp)).rcButton(stringResource(R.string.home_settings), press = press, onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        // A new line fades in over the old one as the day changes
        Crossfade(if (today.dead) today.title else today.status, animationSpec = tween(250), label = "status") { line ->
            Text(
                line,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding),
            )
        }
        Spacer(Modifier.height(6.dp))
        WatchingPill(today, onTurnOn)
    }
}

// Tapped while not watching, it goes to turn the service on
@Composable
private fun WatchingPill(today: Today, onTurnOn: () -> Unit) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Box(
        Modifier
            .rcPressScale(press)
            .height(48.dp)
            .clip(CircleShape)
            .then(if (today.watching) Modifier else Modifier.rcButton(watchingLabel(today), press = press, onClick = onTurnOn)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .border(1.dp, c.border, CircleShape)
                .padding(start = 12.dp, end = if (today.watching) 14.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).background(if (today.watching) c.live else c.danger, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                watchingLabel(today),
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!today.watching) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Count(today: Today, onOpenLimit: () -> Unit) {
    val c = RcTheme.colors
    val reelsToday = text(plural(R.plurals.home_reels_today, today.count))
    // Each place rolls as a reel lands while Home is open
    RollingNumber(
        today.count,
        style = MaterialTheme.typography.displaySmall.copy(
            fontSize = 80.sp,
            lineHeight = 80.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-3).sp,
            fontFeatureSettings = "tnum",
        ),
        color = c.textPrimary,
        modifier = Modifier.semantics { contentDescription = reelsToday },
    )
    Spacer(Modifier.height(2.dp))
    val press = rememberRcPress()
    Box(
        Modifier
            .rcPressScale(press)
            .height(48.dp)
            .clip(CircleShape)
            .rcButton(text(plural(R.plurals.home_daily_limit_reels_change, today.limit)), press = press, onClick = onOpenLimit),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(36.dp).border(1.dp, c.textTertiary, CircleShape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Only the number rolls
            val words = text(plural(R.plurals.home_of_reels, today.limit))
            val number = today.limit.toString()
            val at = words.indexOf(number)
            val style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
            if (at < 0) {
                Text(words, style = style, color = c.textPrimary)
            } else {
                Text(words.substring(0, at), style = style, color = c.textPrimary)
                RollingNumber(today.limit, style = style, color = c.textPrimary)
                Text(words.substring(at + number.length), style = style, color = c.textPrimary)
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Outlined.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(15.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    val health = today.left.toFloat() / today.limit.coerceAtLeast(1)
    val bar by animateFloatAsState(health.coerceIn(0f, 1f), RcMotion.settle(), label = "health")
    Box(
        Modifier
            .width(160.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(c.switchTrackOff)
            .progressSemantics(health),
    ) {
        Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).fillMaxHeight().background(c.accent))
    }
    Spacer(Modifier.height(8.dp))
    Text(
        healthLabel(today),
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        color = c.textSecondary,
    )
}

@Composable
private fun Obituary(
    today: Today,
    perApp: List<AppCount>,
    untilMidnight: Long,
    onOpenLimit: () -> Unit,
    onShare: () -> Unit,
    sharing: Boolean,
) {
    val c = RcTheme.colors
    val lines = obituary(perApp)
    val date = remember { obituaryDate(LocalDate.now()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding)) {
        Spacer(Modifier.height(OBITUARY_TOP_DP.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RcCardShape)
                .background(c.card)
                // Dark: the card carries the moonlight of the gone stage above it (transparent in light)
                .drawBehind { drawRect(Brush.verticalGradient(0f to c.obituaryWash, 0.7f to Color.Transparent)) }
                .rcEdge(c, RcCardShape)
                .padding(18.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (today.ending == Ending.DIES) R.string.home_obituary else R.string.home_the_damage), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary, modifier = Modifier.weight(1f))
                Text(date, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
            }
            Spacer(Modifier.height(8.dp))
            if (lines.isNotEmpty()) {
                Text(lines, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = c.textPrimary)
            }
            Text(
                backAtMidnight(untilMidnight),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = c.textSecondary,
            )
            Spacer(Modifier.height(14.dp))
            ShareObituaryButton(busy = sharing, onClick = onShare, ending = today.ending)
        }
        val press = rememberRcPress()
        Box(
            Modifier
                .rcPressScale(press)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .rcButton(stringResource(R.string.home_raise_the_limit_to_bring, today.name), press = press, onClick = onOpenLimit),
            contentAlignment = Alignment.Center,
        ) {
            // A long scene name wraps once, then ends in an ellipsis
            Text(
                stringResource(R.string.home_raise_the_limit_to_bring, today.name),
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

// What a save leaves for the pet to say; id makes the same limit saved twice say it twice
private class Deal(val limit: Int, val id: Int)

// The pet's bubble, by its top right: "30 reels. Deal." Kept on screen at the right edge.
@Composable
private fun StageBubble(text: String?, visible: Boolean, petTop: Float, petSize: Float, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val edge = with(LocalDensity.current) { RcDimens.ScreenPadding.roundToPx() }
    Box(
        modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val x = (constraints.maxWidth / 2f + petSize * 0.12f).roundToInt().coerceAtMost(constraints.maxWidth - placeable.width - edge)
                val y = (petTop - placeable.height * 0.2f).roundToInt().coerceAtLeast(0)
                placeable.place(x, y)
            }
        },
    ) {
        AnimatedVisibility(
            visible = visible && text != null,
            enter = if (motion) scaleIn(RcMotion.bouncy(), initialScale = 0.6f, transformOrigin = TransformOrigin(0f, 1f)) + fadeIn(tween(140)) else EnterTransition.None,
            exit = if (motion) fadeOut(tween(200)) else ExitTransition.None,
        ) {
            val shape = RoundedCornerShape(18.dp)
            Text(
                text.orEmpty(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = c.textPrimary,
                modifier = Modifier
                    .then(if (c.isDark) Modifier else Modifier.shadow(8.dp, shape, ambientColor = BUBBLE_SHADOW, spotColor = BUBBLE_SHADOW))
                    .clip(shape)
                    .background(c.cardRaised)
                    .rcEdge(c, shape)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

// A door off the home: icon over label
@Composable
private fun Door(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Column(
        modifier
            .rcPressScale(press)
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .rcEdge(c, RoundedCornerShape(16.dp))
            .rcButton(label, press = press, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
    }
}

private val previewApps = listOf(AppCount("com.instagram.android", 23), AppCount("com.google.android.youtube", 11))
// The bubble waits for the sheet to go, then stays this long
private const val DEAL_DELAY_MS = 260L
private const val DEAL_SHOWN_MS = 2_100L
// The good-morning bubble: after Home has faded in, long enough to read, and gone before anything else is asked
private const val GREET_WAIT_MS = 3_000L
private const val GREET_DELAY_MS = 500L
private const val GREET_SHOWN_MS = 2_600L
private const val GREET_OUT_MS = 200L
private val BUBBLE_SHADOW = Color(0x26000000)
// The least room between the count or obituary and the doors
private const val BELOW_GAP_DP = 16
// The room above the obituary card
private const val OBITUARY_TOP_DP = 8
// How far a dead pet is lifted, as a share of its size
private const val DEAD_LIFT = 0.1f
private const val PREVIEW_UNTIL_MIDNIGHT = (5 * 60 + 14) * 60_000L

@Composable
private fun PreviewHome(today: Today, dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    NightHome(
        today, previewApps, PREVIEW_UNTIL_MIDNIGHT, prepare = { null },
        onTurnOn = {}, onScenes = {}, onMake = {}, onStats = {}, onLimits = {}, onSettings = {}, onSetLimit = {},
    )
}

@Preview(name = "Alive, light", widthDp = 390, heightDp = 844)
@Composable
private fun AliveLight() = PreviewHome(Today(18, 30, "Cat", true), dark = false)

@Preview(name = "Alive, dark", widthDp = 390, heightDp = 844)
@Composable
private fun AliveDark() = PreviewHome(Today(18, 30, "Panda", true), dark = true)

@Preview(name = "Dead, light", widthDp = 390, heightDp = 844)
@Composable
private fun DeadLight() = PreviewHome(Today(34, 30, "Cat", true), dark = false)

@Preview(name = "Dead, dark", widthDp = 390, heightDp = 844)
@Composable
private fun DeadDark() = PreviewHome(Today(34, 30, "Panda", true), dark = true)

@Preview(name = "Not watching, light", widthDp = 390, heightDp = 844)
@Composable
private fun NotWatchingLight() = PreviewHome(Today(18, 30, "Cat", false), dark = false)

@Preview(name = "Not watching, dark", widthDp = 390, heightDp = 844)
@Composable
private fun NotWatchingDark() = PreviewHome(Today(18, 30, "Cat", false), dark = true)

@Preview(name = "Dead, long name", widthDp = 390, heightDp = 844)
@Composable
private fun DeadLongName() = PreviewHome(Today(34, 30, "A very long scene name that keeps going", true), dark = true)

@Preview(name = "Small, big font, alive", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun SmallAlive() = PreviewHome(Today(18, 30, "Cat", true), dark = false)

@Preview(name = "Small, big font, dead", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun SmallDead() = PreviewHome(Today(34, 30, "A very long scene name that keeps going", true), dark = true)

@Preview(name = "Landscape, alive", widthDp = 800, heightDp = 360)
@Composable
private fun LandscapeAlive() = PreviewHome(Today(18, 30, "Cat", true), dark = false)

@Preview(name = "Landscape, dead", widthDp = 800, heightDp = 360)
@Composable
private fun LandscapeDead() = PreviewHome(Today(34, 30, "Cat", true), dark = true)
