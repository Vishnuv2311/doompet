package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.stageAt
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.findActivity
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemMark
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.floor
import kotlin.math.roundToInt

// One market scene's page, reached from the market's stage. A 344 dp stage with a Big / On a reel switch, the
// name, Its day (a slider whose stage follows it), facts, the idea, and Use it / Make it mine pinned below.
//
// Only this page's scene moves. The market screen under it is out of the tree while this is open (MainActivity
// shows the top of its stack only), so its stage is gone; this stage stops on ON_PAUSE too.
// The pack is fetched when the page opens: the tap on the stage's name or victim that brought you here is the tap
// (the market's stage has usually fetched it already, so it comes from the cache). With animations off in system
// settings nothing is fetched and the page shows stills.
// The page comes in with a short fade. The mockup flies the victim from the market's stage to this stage; that
// needs a shared-element scope around both screens, which the app's string back stack (one screen composed at a
// time) can't give without being restructured, so it is left out.
@Composable
fun MarketSceneScreen(
    listingId: String,
    count: Int,
    limit: Int,
    inUse: SceneRef,
    // "Make it mine" opens the chooser sheet; the way picked there goes to the caller
    onMakeItMine: (listing: Listing, way: MakeItMineWay) -> Unit,
    onBack: () -> Unit,
    model: MarketSceneViewModel = hiltViewModel(key = "market-scene:$listingId"),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val animate = rememberAnimationsOn()
    // A rotation, a theme or font change rebuilds the page but keeps the model (the activity's) and what it is doing
    // (Use it, a report): the page isn't closed then, nor opened again while the model still holds it. After process
    // death the model is new and blank, so it opens.
    var openedFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(listingId) {
        if (openedFor != listingId || model.state.value == MarketSceneState()) model.open(listingId, animate)
        openedFor = listingId
    }
    DisposableEffect(listingId) {
        onDispose { if (context.findActivity()?.isChangingConfigurations != true) model.close() }
    }
    LaunchedEffect(inUse, state.listing) { model.markInUse(inUse) }
    var paused by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { paused = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { paused = false }

    // The page's own count, 0 to its day's limit (the user's, but at most 30): Its day, Throw one and the pretend
    // reel move it. It starts healthy; today's count is never changed.
    val dayLimit = previewLimit(limit)
    var pageCount by rememberSaveable { mutableIntStateOf(0) }
    var reel by rememberSaveable { mutableStateOf(false) }

    var announced by remember { mutableIntStateOf(state.usedCount) }
    LaunchedEffect(state.usedCount) {
        val rose = announcesUse(announced, state.usedCount)
        announced = state.usedCount
        if (rose) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            Toast.makeText(context, R.string.toast_takes_over_next_reel, Toast.LENGTH_SHORT).show()
        }
    }

    val fade = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (fade.value < 1f) fade.animateTo(1f, tween(FADE_MS)) }

    val load: suspend (Listing, Int, Int) -> ImageBitmap? = remember(model) { { l, stage, px -> model.still(l, stage, px) } }
    val peek = remember(model) { { l: Listing, stage: Int -> model.peekStill(l, stage) } }
    val prepare: suspend (String) -> PreparedScene? = remember(model) { { id -> model.prepareScene(id) } }
    val progress = model.useProgress.collectAsStateWithLifecycle()
    val useProgress = remember(progress) { { progress.value } }
    // The sheet's listing, kept by id so the sheet stays open through a rotation
    var mineId by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = mineId?.let { id -> (state.listing as? PageListing.Ready)?.listing?.takeIf { it.id == id } }
    MarketSceneContent(
        state = state,
        count = pageCount,
        limit = dayLimit,
        reel = reel,
        paused = paused,
        animate = animate,
        useProgress = useProgress,
        load = load,
        peek = peek,
        prepare = prepare,
        onCount = { pageCount = it.coerceIn(0, dayLimit) },
        onReel = { reel = it },
        onThrow = {
            pageCount = stageCountAfterThrow(pageCount, dayLimit)
            model.wake()
        },
        onScroll = {
            pageCount = countAfterScroll(pageCount, dayLimit)
            model.wake()
        },
        onUse = model::use,
        onRetry = model::retry,
        onMakeItMine = { mineId = it.id },
        onReport = model::openReport,
        onReason = model::report,
        onReportDone = model::closeReport,
        onHide = { model.hideCreator(onBack) },
        onBack = onBack,
        modifier = Modifier.graphicsLayer { alpha = fade.value },
    )
    mine?.let { listing ->
        MakeItMineSheet(
            listing = listing,
            load = load,
            onWay = { way ->
                mineId = null
                onMakeItMine(listing, way)
            },
            onDismiss = { mineId = null },
        )
    }
}

// The page without its model, so previews can show it
@Composable
internal fun MarketSceneContent(
    state: MarketSceneState,
    count: Int,
    limit: Int,
    reel: Boolean,
    paused: Boolean,
    animate: Boolean,
    useProgress: () -> Float,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    peek: (Listing, Int) -> ImageBitmap?,
    prepare: suspend (String) -> PreparedScene?,
    onCount: (Int) -> Unit,
    onReel: (Boolean) -> Unit,
    onThrow: () -> Unit,
    onScroll: () -> Unit,
    onUse: () -> Unit,
    onRetry: () -> Unit,
    onMakeItMine: (Listing) -> Unit,
    onReport: () -> Unit,
    onReason: (dev.vishnuv.realitycheck.cloud.ReportReason) -> Unit,
    onReportDone: () -> Unit,
    onHide: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val listing = (state.listing as? PageListing.Ready)?.listing
    Column(modifier.fillMaxSize().background(c.background)) {
        PageTopBar(listing, onReport, onHide, onBack)
        when (state.listing) {
            PageListing.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp).clearAndSetSemantics { contentDescription = str(R.string.market_scene_loading_the_scene) },
                    color = c.textPrimary,
                    trackColor = c.textTertiary,
                    strokeWidth = 2.dp,
                )
            }
            PageListing.Gone -> Message(null, GONE, ProblemIcon.ALERT, null, onBack)
            PageListing.Offline -> Message(stringResource(R.string.market_offline_head), CANT_REACH, ProblemIcon.OFFLINE, onRetry, onBack)
            is PageListing.Ready -> ReadyPage(
                listing = state.listing.listing,
                state = state,
                count = count,
                limit = limit,
                reel = reel,
                paused = paused,
                animate = animate,
                useProgress = useProgress,
                load = load,
                peek = peek,
                prepare = prepare,
                onCount = onCount,
                onReel = onReel,
                onThrow = onThrow,
                onScroll = onScroll,
                onUse = onUse,
                onRetry = onRetry,
                onMakeItMine = onMakeItMine,
                modifier = Modifier.weight(1f),
            )
        }
    }
    val phase = state.report
    if (phase != null && listing != null) {
        MarketReportSheet(
            phase = phase,
            handle = listing.handle,
            onReason = onReason,
            onDone = onReportDone,
            onHide = onHide,
            onDismiss = onReportDone,
        )
    }
}

// Back on the left; the flag and the overflow on the right once there is a scene to report or hide
@Composable
private fun PageTopBar(listing: Listing?, onReport: () -> Unit, onHide: () -> Unit, onBack: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val c = RcTheme.colors
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack)
        Spacer(Modifier.weight(1f))
        if (listing != null) {
            RcIconButton(Icons.Outlined.Flag, stringResource(R.string.market_report_report_this_scene), onReport)
            Box {
                RcIconButton(Icons.Rounded.MoreVert, stringResource(R.string.limit_more), { menu = true })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.sheet) {
                    DropdownMenuItem(
                        text = { Text(hideLabel(listing.handle), color = c.danger) },
                        onClick = {
                            menu = false
                            onHide()
                        },
                    )
                }
            }
        }
    }
}

// The scene can't be shown: what happened, and the way out (Try again where asking again could help)
@Composable
private fun Message(head: String?, text: String, icon: ProblemIcon, onRetry: (() -> Unit)?, onBack: () -> Unit) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = RcDimens.ScreenPadding * 2)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        ProblemMark(icon, size = 64.dp)
        if (head != null) {
            Text(head, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        } else {
            Text(text, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        }
        if (onRetry != null) RcSecondaryButton(stringResource(R.string.problem_try_again), onClick = onRetry, modifier = Modifier.fillMaxWidth())
        RcSecondaryButton(stringResource(R.string.action_back), onClick = onBack, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyPage(
    listing: Listing,
    state: MarketSceneState,
    count: Int,
    limit: Int,
    reel: Boolean,
    paused: Boolean,
    animate: Boolean,
    useProgress: () -> Float,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    peek: (Listing, Int) -> ImageBitmap?,
    prepare: suspend (String) -> PreparedScene?,
    onCount: (Int) -> Unit,
    onReel: (Boolean) -> Unit,
    onThrow: () -> Unit,
    onScroll: () -> Unit,
    onUse: () -> Unit,
    onRetry: () -> Unit,
    onMakeItMine: (Listing) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val notice = pageNotice(state.error, state.broken)
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PageStage(listing, state, count, limit, reel, paused, animate, load, peek, prepare, onReel, onThrow, onScroll)
            MarketProblem(
                notice,
                Modifier.padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, top = 4.dp),
                onRetry = if (notice == CANT_REACH) onRetry else null,
            )
            Column(Modifier.padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, top = 12.dp)) {
                Text(
                    listing.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
                    color = c.textPrimary,
                )
                Text(stringResource(R.string.market_scene_by, listing.handle), style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
            ItsDay(listing.stages, { listing.stageAt(it, limit) }, count, limit, animate, onCount, Modifier.padding(top = 14.dp))
            FlowRow(
                Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Fact(listing.style.label)
                Fact(stringResource(R.string.market_scene_frames, listing.frames))
                Fact(formatSize(listing.bytes))
            }
            if (listing.idea.isNotBlank()) {
                Text(
                    listing.idea,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(top = 14.dp, bottom = 16.dp),
                )
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
        NightFooter {
            Text(
                stringResource(R.string.market_scene_free_it_takes_over_at),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UseButton(pageUseLook(state.using, state.inUse, state.broken), useProgress, onUse, Modifier.weight(1f))
                BarButton(stringResource(R.string.builder_make_it_mine), c.card, c.textPrimary, enabled = true, onClick = { onMakeItMine(listing) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Fact(text: String) {
    val c = RcTheme.colors
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = c.textSecondary,
        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(c.card).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

// ---- The stage ----

internal const val STAGE_PAGE_DP = 344
// The middle of the victim on that stage
internal const val STAGE_VICTIM_Y_DP = STAGE_PAGE_DP - VICTIM_BOTTOM_DP - VICTIM_DP / 2
private const val FADE_MS = 200
// On a reel the victim is the widget's real size, 80 dp, with its box's top-left 14 dp in and 52 dp down
private const val REEL_VICTIM_DP = 80
private const val REEL_VICTIM_LEFT_DP = 14
private const val REEL_VICTIM_TOP_DP = 52
private const val REEL_PAGES = 5
private val ReelEasing = CubicBezierEasing(0.3f, 0f, 0f, 1f)

// The listing's victim on the shared stage: its live scene over its picture
@Composable
private fun PageStage(
    listing: Listing,
    state: MarketSceneState,
    count: Int,
    limit: Int,
    reel: Boolean,
    paused: Boolean,
    animate: Boolean,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    peek: (Listing, Int) -> ImageBitmap?,
    prepare: suspend (String) -> PreparedScene?,
    onReel: (Boolean) -> Unit,
    onThrow: () -> Unit,
    onScroll: () -> Unit,
) {
    val c = RcTheme.colors
    val localId = state.stageLocalId
    val dead = count >= limit.coerceAtLeast(1)
    var liveReady by remember(localId, paused) { mutableStateOf(false) }
    ReelStage(
        reel = reel,
        animate = animate,
        onReel = onReel,
        onThrow = onThrow,
        onScroll = onScroll,
        extra = {
            if (state.downloading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 18.dp)
                        .size(20.dp)
                        .clearAndSetSemantics { contentDescription = str(R.string.market_scene_getting_the_scene) },
                    color = c.textPrimary,
                    trackColor = c.textTertiary,
                    strokeWidth = 2.dp,
                )
            }
        },
    ) {
        if (!paused) {
            // A new pack builds a new player; a scene is never swapped inside one
            key(localId) {
                val prepareScene: suspend (Int) -> PreparedScene? = if (localId == null) {
                    NO_SCENE
                } else {
                    remember(localId) { { _: Int -> prepare(localId)?.also { liveReady = true } } }
                }
                Stage(
                    prepare = prepareScene,
                    count = count,
                    limit = limit,
                    dead = dead,
                    description = listing.name,
                    petY = STAGE_VICTIM_Y_DP.dp,
                    petSize = VICTIM_DP.dp,
                    modifier = Modifier.fillMaxWidth().height(STAGE_PAGE_DP.dp),
                    edge = c.background,
                    // The spotlight steps aside for the reel
                    light = !reel,
                    everyRiseHits = true,
                )
            }
        }
        WalkOnVictim(
            listing = listing,
            stage = listing.stageAt(count, limit),
            shownLive = liveReady && !paused,
            animate = false,
            load = load,
            peek = peek,
            modifier = Modifier.fillMaxWidth().height(STAGE_PAGE_DP.dp),
            floor = !reel,
        )
    }
}

// The 344 dp stage a scene is tried on, in the market and on a scene's own page: Big or On a reel, Throw one, and
// the pretend reel. The victim is one scene box of fixed size (VICTIM_DP, its middle at STAGE_VICTIM_Y_DP), scaled
// and moved to the reel the same way the market's stage shrinks it, so the scene is never made again when the
// switch moves.
@Composable
internal fun ReelStage(
    reel: Boolean,
    animate: Boolean,
    onReel: (Boolean) -> Unit,
    onThrow: () -> Unit,
    onScroll: () -> Unit,
    extra: @Composable BoxScope.() -> Unit = {},
    victim: @Composable BoxScope.() -> Unit,
) {
    val c = RcTheme.colors
    val reelAmount by animateFloatAsState(if (reel) 1f else 0f, if (animate) tween(320, easing = ReelEasing) else snap(), label = "reel")
    val reelNow = remember(reelAmount) { { reelAmount } }
    var reelPage by rememberSaveable { mutableIntStateOf(0) }
    val victimBottom = STAGE_PAGE_DP - VICTIM_BOTTOM_DP

    Box(Modifier.fillMaxWidth().height(STAGE_PAGE_DP.dp).clipToBounds()) {
        ReelBackdrop(reelNow, reelPage, animate)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .requiredHeight(STAGE_PAGE_DP.dp)
                .graphicsLayer {
                    val p = reelNow()
                    val s = 1f - p * (1f - REEL_VICTIM_DP / VICTIM_DP.toFloat())
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, victimBottom / STAGE_PAGE_DP.toFloat())
                    translationX = p * ((REEL_VICTIM_LEFT_DP + REEL_VICTIM_DP / 2).dp.toPx() - size.width / 2)
                    translationY = p * ((REEL_VICTIM_TOP_DP + REEL_VICTIM_DP - victimBottom).dp.toPx())
                },
            content = victim,
        )
        extra()
        if (reel) {
            Text(
                stringResource(R.string.market_scene_real_size),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold),
                color = c.onInverse,
                modifier = Modifier
                    .offset(x = REEL_VICTIM_LEFT_DP.dp, y = (REEL_VICTIM_TOP_DP + REEL_VICTIM_DP + 2).dp)
                    .graphicsLayer { alpha = reelNow() }
                    .clip(RoundedCornerShape(5.dp))
                    .background(c.inverse.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clearAndSetSemantics { },
            )
            val press = rememberRcPress()
            Box(
                Modifier
                    .rcPressScale(press)
                    .align(Alignment.BottomEnd)
                    .padding(end = 56.dp, bottom = 16.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(c.accent)
                    .rcButton(stringResource(R.string.market_scene_scroll_a_reel), press = press) {
                        // Only ever forward: the page's tint comes round again (reelTint), the reel never rewinds
                        reelPage += 1
                        onScroll()
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.market_scene_scroll_a_reel), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.onAccent, maxLines = 1)
            }
        } else {
            ThrowOneButton(onThrow, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp))
        }
        ViewSwitch(reel, onReel, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
    }
}

private val NO_SCENE: suspend (Int) -> PreparedScene? = { null }

// Big | On a reel: two segments on a grey pill, the chosen one on the page's colour
@Composable
private fun ViewSwitch(reel: Boolean, onReel: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Row(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(if (reel) c.inverse.copy(alpha = 0.55f) else c.inverse.copy(alpha = 0.12f))
            .padding(3.dp)
            .selectableGroup(),
    ) {
        listOf(false to stringResource(R.string.market_scene_big), true to stringResource(R.string.market_scene_on_a_reel)).forEach { (value, label) ->
            val on = reel == value
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.background else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onReel(value) })
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (on) c.textPrimary else if (reel) c.onInverse else c.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

// Which of the five tints a page of the pretend reel has: they come round again as the reel goes on
internal fun reelTint(page: Int): Int = page.mod(REEL_PAGES)

// The pretend reel: an endless run of pages, one of five tints each, that slides up a page for each "Scroll a
// reel", drawn behind the scene box. Only the page in view and the one coming in are composed. Colours come from
// the theme; the pages are only blurs of them, with a caption and the reel app's buttons.
@Composable
private fun ReelBackdrop(amount: () -> Float, page: Int, animate: Boolean) {
    val c = RcTheme.colors
    val offset = animateFloatAsState(page.toFloat(), if (animate) tween(360, easing = ReelEasing) else snap(), label = "reelPage")
    // Changes only when a page has gone by, so the slide itself is drawing work, not composition
    val first by remember { derivedStateOf { floor(offset.value).toInt() } }
    val tints = listOf(c.accent, c.stagePool, c.stageCold, c.textSecondary, c.danger)
    Box(Modifier.fillMaxWidth().height(STAGE_PAGE_DP.dp).graphicsLayer { alpha = amount() }.background(c.inverse).clipToBounds()) {
        for (index in first..first + 1) {
            key(index) {
                val tint = tints[reelTint(index)]
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(STAGE_PAGE_DP.dp)
                        .graphicsLayer { translationY = (index - offset.value) * STAGE_PAGE_DP.dp.toPx() }
                        .background(Brush.verticalGradient(listOf(lerp(c.inverse, tint, 0.14f), lerp(c.inverse, tint, 0.5f)))),
                ) {
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Bar(150)
                        Bar(104)
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listOf(Icons.Rounded.Visibility, Icons.Rounded.Share, Icons.Rounded.MoreVert).forEach {
                Icon(it, contentDescription = null, tint = c.onInverse.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Bar(widthDp: Int) {
    Box(Modifier.width(widthDp.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(RcTheme.colors.onInk.copy(alpha = 0.55f)))
}

// ---- Its day ----

// A slider from 0 to the daily limit with a tick where each stage begins. The stage follows it, and the thumb pops
// and ticks (a haptic) each time it crosses into another stage.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItsDay(stages: List<Float>, stageAt: (Int) -> Int, count: Int, limit: Int, animate: Boolean, onCount: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val max = limit.coerceAtLeast(1)
    val stage = stageAt(count)
    val pop = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(stage) }
    LaunchedEffect(stage) {
        if (stage != seen) {
            seen = stage
            if (animate) {
                pop.snapTo(1.35f)
                pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            }
        }
    }
    // "3 of 1 reel": the plural follows the limit
    val ofReels = text(plural(R.plurals.market_scene_of_reels, limit, count))
    Column(modifier.padding(horizontal = RcDimens.ScreenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.market_scene_its_day), style = MaterialTheme.typography.titleSmall, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text(
                ofReels,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
            )
        }
        Slider(
            value = count.toFloat(),
            onValueChange = { v ->
                val next = v.roundToInt().coerceIn(0, max)
                if (next != count) {
                    if (stageAt(next) != stage) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onCount(next)
                }
            },
            valueRange = 0f..max.toFloat(),
            steps = max - 1,
            thumb = {
                Box(
                    Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                        }
                        .clip(CircleShape)
                        .background(c.slider)
                        .border(3.dp, c.background, CircleShape),
                )
            },
            track = { slider ->
                val fraction = { (slider.value / max).coerceIn(0f, 1f) }
                DayTrack(fraction, stages, c.slider, c.switchTrackOff, c.textSecondary)
            },
            modifier = Modifier.semantics { stateDescription = ofReels },
        )
    }
}

// The track: grey, filled to the thumb, with a tick at the start of each stage. The slider gives the track the
// width its thumb travels, so a stage's fraction lands where the thumb will be.
@Composable
private fun DayTrack(fraction: () -> Float, stages: List<Float>, active: Color, inactive: Color, tick: Color) {
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val h = 6.dp.toPx()
        val top = (size.height - h) / 2
        val round = CornerRadius(h / 2)
        drawRoundRect(inactive, Offset(0f, top), Size(size.width, h), round)
        drawRoundRect(active, Offset(0f, top), Size(size.width * fraction(), h), round)
        val half = 8.dp.toPx()
        stages.forEach { f ->
            val x = size.width * f.coerceIn(0f, 1f)
            drawLine(tick, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

// ---- Previews ----

private fun sample(idea: String = "A moth that will not leave the lamp alone, and a lamp that has had enough.") = Listing(
    id = "listing-1",
    name = str(R.string.make_it_mine_moth_vs_lamp),
    idea = idea,
    style = KitStyle.CLAY,
    frames = 24,
    bytes = 1_240_000,
    stages = listOf(0f, 0.3f, 0.65f, 1f),
    stills = List(4) { "market/listing-1/s$it.webp" },
    pack = "market/listing-1/r1.doompet",
    revision = 1,
    handle = "maker.1",
    creator = "0123456789abcdef",
    sets = emptyList(),
    rank = 0,
    publishedAt = 0,
)

@Composable
private fun PreviewPage(
    dark: Boolean,
    state: MarketSceneState,
    count: Int = 12,
    reel: Boolean = false,
    useProgress: Float = 0f,
) {
    val picture = ImageBitmap.imageResource(R.drawable.style_clay)
    DoomPetTheme(darkTheme = dark) {
        MarketSceneContent(
            state = state,
            count = count,
            limit = 30,
            reel = reel,
            paused = false,
            animate = false,
            useProgress = { useProgress },
            load = { _, _, _ -> picture },
            peek = { _, _ -> null },
            prepare = { null },
            onCount = {},
            onReel = {},
            onThrow = {},
            onScroll = {},
            onUse = {},
            onRetry = {},
            onMakeItMine = {},
            onReport = {},
            onReason = {},
            onReportDone = {},
            onHide = {},
            onBack = {},
        )
    }
}

private fun readyState() = MarketSceneState(listing = PageListing.Ready(sample()))

@Preview(name = "Scene page, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageLightPreview() = PreviewPage(false, readyState())

@Preview(name = "Scene page, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageDarkPreview() = PreviewPage(true, readyState())

@Preview(name = "Scene page, on a reel, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageReelLightPreview() = PreviewPage(false, readyState(), count = 4, reel = true)

@Preview(name = "Scene page, on a reel, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageReelDarkPreview() = PreviewPage(true, readyState(), count = 4, reel = true)

@Preview(name = "Scene page, dead, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageDeadPreview() = PreviewPage(false, readyState(), count = 30)

@Preview(name = "Scene page, getting it, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageUsingPreview() = PreviewPage(true, readyState().copy(using = true), useProgress = 0.45f)

@Preview(name = "Scene page, in use, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageInUsePreview() = PreviewPage(false, readyState().copy(inUse = true))

@Preview(name = "Scene page, can't be used, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageBrokenPreview() = PreviewPage(true, readyState().copy(broken = true, error = dev.vishnuv.realitycheck.market.MarketError.Broken))

@Preview(name = "Scene page, no network, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageOfflinePreview() = PreviewPage(false, readyState().copy(error = dev.vishnuv.realitycheck.market.MarketError.Offline))

@Preview(name = "Scene page, gone, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageGoneLightPreview() = PreviewPage(false, MarketSceneState(listing = PageListing.Gone))

@Preview(name = "Scene page, gone, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageGoneDarkPreview() = PreviewPage(true, MarketSceneState(listing = PageListing.Gone))

@Preview(name = "Scene page, listing offline, dark", widthDp = 411, heightDp = 891)
@Composable
private fun PageListingOfflinePreview() = PreviewPage(true, MarketSceneState(listing = PageListing.Offline))

@Preview(name = "Scene page, reporting, light", widthDp = 411, heightDp = 891)
@Composable
private fun PageReportPreview() = PreviewPage(false, readyState().copy(report = ReportPhase.Thanks))
