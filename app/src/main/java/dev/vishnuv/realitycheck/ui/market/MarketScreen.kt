package dev.vishnuv.realitycheck.ui.market

import androidx.compose.ui.semantics.semantics
import dev.vishnuv.realitycheck.util.Strings
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.ALL
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketCollection
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.MarketSort
import dev.vishnuv.realitycheck.market.OFFLINE_COPY
import dev.vishnuv.realitycheck.market.sectionsOf
import dev.vishnuv.realitycheck.market.tileLabels
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The market, option C ("The audition"): your stage on top, a tray of every scene below. A tap on a tile puts that
// scene on the stage; the tray scrolls under the stage and shrinks it to the widget's real size.
// Only the stage's one scene ever plays, and only while this screen is in front; tiles are stills.
@Composable
fun MarketScreen(
    count: Int,
    limit: Int,
    inUse: SceneRef,
    onOpen: (String) -> Unit,
    // "Make it mine" opens the chooser sheet; the way picked there goes to the caller
    onMakeItMine: (listing: Listing, way: MakeItMineWay) -> Unit,
    onMake: () -> Unit,
    onBack: () -> Unit,
    model: MarketViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    // With animations off in system settings: stills only, no flights, and no scene is fetched for the stage
    val animate = rememberAnimationsOn()
    // The stage's Throw one runs a try-out day, at most 30 reels long
    LaunchedEffect(Unit) { model.open(previewLimit(limit), animate) }
    LaunchedEffect(limit) { model.bind(previewLimit(limit)) }
    LaunchedEffect(inUse, state.feed) { model.markInUse(inUse) }
    // The stage stops and lets go of its scene whenever the screen is not in front
    var paused by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { paused = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { paused = false }
    // Use it finished: say when it takes over
    var announced by remember { mutableIntStateOf(state.usedCount) }
    LaunchedEffect(state.usedCount) {
        if (state.usedCount != announced) {
            announced = state.usedCount
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            Toast.makeText(context, R.string.toast_takes_over_next_reel, Toast.LENGTH_SHORT).show()
        }
    }
    // Remembered, so a change of state hands the content the same functions and a skipped part stays skipped
    val load: suspend (Listing, Int, Int) -> ImageBitmap? = remember(model) { { l, stage, px -> model.still(l, stage, px) } }
    val peek = remember(model) { { l: Listing, stage: Int -> model.peekStill(l, stage) } }
    val prepare: suspend (String, Int) -> PreparedScene? = remember(model) { { id, px -> model.prepareScene(id, px) } }
    val onSelect = remember(model) { { id: String -> model.select(id) } }
    val onChip = remember(model) { { id: String -> model.setChip(id) } }
    val onSort = remember(model) { { sort: MarketSort -> model.setSort(sort) } }
    val onThrow = remember(model) { { model.throwOne() } }
    val onReady = remember(model) { { model.stageReady() } }
    val onUse = remember(model) { { model.use() } }
    val onRetry = remember(model) { { model.retry() } }
    val onRefresh = remember(model) { { model.pullRefresh() } }
    // The download's progress is read only where it is drawn (the Use button), never here
    val progress = model.useProgress.collectAsStateWithLifecycle()
    val useProgress = remember(progress) { { progress.value } }
    // Back leaves the market (the stage's back and the phone's go the same way). Once the screen is gone, after its
    // fade so nothing reorders on the way out, the sort goes back to Hot for the next visit. A rotation, or a page
    // opened from here and closed again, keeps it.
    var leaving by remember { mutableStateOf(false) }
    val back by rememberUpdatedState(onBack)
    val leave = remember {
        {
            leaving = true
            back()
        }
    }
    BackHandler(enabled = !leaving, onBack = leave)
    val currentLeaving by rememberUpdatedState(leaving)
    DisposableEffect(model) { onDispose { if (currentLeaving) model.left() } }
    // The sheet's listing, kept by id so the sheet stays open through a rotation
    var mineId by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = mineId?.let { id -> (state.feed as? MarketFeed.Ready)?.listings?.firstOrNull { it.id == id } }
    MarketContent(
        state = state,
        count = count,
        limit = limit,
        paused = paused,
        animate = animate,
        useProgress = useProgress,
        load = load,
        peek = peek,
        prepare = prepare,
        onSelect = onSelect,
        onChip = onChip,
        onSort = onSort,
        onThrow = onThrow,
        onReady = onReady,
        onUse = onUse,
        onRetry = onRetry,
        onRefresh = onRefresh,
        onOpen = onOpen,
        onMakeItMine = { mineId = it.id },
        onMake = onMake,
        onBack = leave,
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

// The screen without its model, so previews can show it
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarketContent(
    state: MarketUiState,
    count: Int,
    limit: Int,
    paused: Boolean,
    animate: Boolean,
    useProgress: () -> Float,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    peek: (Listing, Int) -> ImageBitmap?,
    prepare: suspend (String, Int) -> PreparedScene?,
    onSelect: (String) -> Unit,
    onChip: (String) -> Unit,
    onThrow: () -> Unit,
    onUse: () -> Unit,
    onReady: () -> Unit = {},
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onMakeItMine: (Listing) -> Unit,
    onMake: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit = {},
    initialCollapse: Float = 0f,
    onSort: (MarketSort) -> Unit = {},
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val collapse = remember { StageCollapse(with(density) { COLLAPSE_DP.dp.toPx() }, initialCollapse) }
    val fraction = remember(collapse) { collapse::fraction }
    val visible = remember(state.feed, state.chip, state.hidden, state.sort) { state.visible() }
    val listing = visible.firstOrNull { it.id == state.selected }
    // The tiles' pills, once per list and sort. The clock is read with the feed, so New doesn't flip while it shows.
    val now = remember(state.feed) { System.currentTimeMillis() }
    val labels = remember(visible, state.sort, now) { tileLabels(visible, state.sort, now) }
    // The sort sheet is open; kept through a rotation, as the sort itself is (the model holds that)
    var sorting by rememberSaveable { mutableStateOf(false) }
    // Across: the styles the market holds. Down: the admin's collections as titled sections (Trending, Animals...).
    val chips = remember(state.feed, state.hidden) { chipsFor(state.styles()) }
    val sections = remember(visible, state.collections) { sectionsOf(visible, state.collections) }
    val tray = if (c.isDark) c.tile else c.card
    val trayShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val barPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val selectedBroken = listing != null && listing.id in state.broken
    val notice = notice(state, selectedBroken)
    val pull = rememberPullToRefreshState()
    val grid = rememberLazyGridState()
    // A new sort takes the tray back to its top while the tiles slide to their places. The first composition, and
    // the one after a rotation, stays where it was.
    val shownSort = remember { arrayOf(state.sort) }
    LaunchedEffect(state.sort) {
        if (shownSort[0] == state.sort) return@LaunchedEffect
        shownSort[0] = state.sort
        if (animate) grid.animateScrollToItem(0) else grid.scrollToItem(0)
    }
    val scope = rememberCoroutineScope()
    val flight = remember { VictimFlight() }
    // The tapped tile's picture flies to the stage; the one already there stays put
    val fly: (String, ImageBitmap, LayoutCoordinates) -> Unit = { id, image, at ->
        if (animate && id != state.selected) flight.launch(id, image, at)
    }
    // A tap on a tile opens the stage again, as a photo picker brings its preview back, and keeps the tile in view
    // The stage grows and the tray scrolls in one motion, so the tile glides to where it stays in view
    val pick: (String, String) -> Unit = { key, id ->
        onSelect(id)
        scope.launch {
            val from = collapse.px()
            val info = grid.layoutInfo
            val tile = info.visibleItemsInfo.firstOrNull { it.key == key }
            // The tray loses the stage's growth at its top, so its visible bottom moves up by as much
            val bottom = info.viewportEndOffset - info.afterContentPadding - from
            val need = tile?.let { (it.offset.y + it.size.height - bottom).coerceAtLeast(0f) } ?: 0f
            if (from <= 0f && need <= 0f) return@launch
            if (!animate) {
                collapse.setPx(0f)
                withFrameNanos { }
                grid.scrollBy(need)
                return@launch
            }
            var done = 0f
            grid.scroll {
                animate(0f, 1f, animationSpec = tween(350, easing = FastOutSlowInEasing)) { p, _ ->
                    collapse.setPx(from * (1f - p))
                    done += scrollBy(need * p - done)
                }
            }
            // Near the list's end the tray can only scroll once its smaller size is laid out
            if (need - done > 0.5f) {
                withFrameNanos { }
                grid.animateScrollBy(need - done)
            }
        }
    }

    // The pull sits outside the stage's collapse, so a pull down first opens the stage and only then refreshes
    Box(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .pullToRefresh(isRefreshing = state.refreshing, state = pull, enabled = state.feed !is MarketFeed.Loading, onRefresh = onRefresh)
            .nestedScroll(collapse.connection),
    ) {
        Column(Modifier.fillMaxSize()) {
            MarketStage(
                fraction = fraction,
                listing = listing,
                state = state,
                count = count,
                limit = limit,
                paused = paused,
                animate = animate,
                load = load,
                peek = peek,
                prepare = prepare,
                onOpen = { listing?.let { onOpen(it.id) } },
                onThrow = onThrow,
                onBack = onBack,
                onReady = onReady,
                flight = flight,
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(trayShape)
                    .background(tray)
                    .border(1.dp, c.tileLine, trayShape),
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c.textTertiary),
                )
                Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                    MarketChips(
                        chips,
                        state.chip,
                        onChip,
                        sort = state.sort,
                        sorting = sorting,
                        onSort = { sorting = true },
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                    // At the top of the list, over what is loaded (an offline refresh keeps the list)
                    MarketProblem(
                        notice,
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 8.dp),
                        onRetry = if (notice == CANT_REACH) onRetry else null,
                        boxed = true,
                    )
                    when {
                        // Tiles in their final shape while the list comes, so nothing jumps when it lands
                        state.feed is MarketFeed.Loading -> LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize().semantics { contentDescription = str(R.string.market_loading_the_market) },
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = BAR_HEIGHT + barPad + 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            userScrollEnabled = false,
                        ) {
                            items(SKELETON_TILES) { SkeletonTile() }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            state = grid,
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = BAR_HEIGHT + barPad + 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            sections.forEach { section ->
                                section.label?.let { label ->
                                    item(key = "title/${section.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
                                        SectionTitle(label, Modifier.animateItem())
                                    }
                                }
                                // A listing can sit in several sections, so a tile's key is its section and its id
                                items(section.listings, key = { "${section.id}/${it.id}" }, contentType = { "tile" }) { item ->
                                    val key = "${section.id}/${item.id}"
                                    MarketTile(
                                        listing = item,
                                        // Tiles show every scene healthy, whatever today's count
                                        count = 0,
                                        limit = limit,
                                        selected = item.id == state.selected,
                                        inUse = item.id == state.inUseListing,
                                        load = load,
                                        peek = peek,
                                        onClick = { pick(key, item.id) },
                                        onLaunch = { image, at -> fly(item.id, image, at) },
                                        modifier = Modifier.animateItem(),
                                        label = labels[item.id],
                                    )
                                }
                            }
                            // Offline with nothing loaded isn't "nothing here": the line above says what happened
                            if (visible.isNotEmpty() || !state.offline) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    if (visible.isEmpty()) EmptyNotice(onMake) else ListEnd(onMake)
                                }
                            }
                        }
                    }
                }
                PullToRefreshDefaults.Indicator(
                    state = pull,
                    isRefreshing = state.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = c.card,
                    color = c.textPrimary,
                )
            }
        }
        if (listing != null) {
            ActionBar(
                tray = tray,
                look = useLook(state, listing, selectedBroken),
                progress = useProgress,
                onUse = onUse,
                onMakeItMine = { onMakeItMine(listing) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        // Over everything, so the picture passes over the tray's edge and the buttons
        FlightLayer(flight)
    }
    if (sorting) MarketSortSheet(state.sort, onPick = onSort, onDismiss = { sorting = false })
}

// The market's lines for no network (shown under "You're offline"), a scene that left, and one that won't play
internal val CANT_REACH: String get() = OFFLINE_COPY
internal val GONE: String get() = str(R.string.market_gone)
internal val BROKEN: String get() = str(R.string.market_broken)

// The one line under the chips, if there is something to say. Gone and broken are about the scene on the stage.
internal fun notice(state: MarketUiState, selectedBroken: Boolean): String? = when {
    state.error == MarketError.Gone -> GONE
    selectedBroken || state.error == MarketError.Broken -> BROKEN
    state.offline -> CANT_REACH
    else -> null
}

// All, then the collections in the config's order
internal fun chipsFor(styles: List<KitStyle>): List<MarketChip> =
    listOf(MarketChip(ALL, "All")) + styles.map { MarketChip(it.name, it.label) }

// How the Use it button reads
internal enum class UseLook { USE, GETTING, IN_USE, OFF }

internal fun useLook(state: MarketUiState, listing: Listing, broken: Boolean): UseLook = when {
    // Only the listing being fetched reads "Getting it"; while one is, no other can be used
    state.usingId == listing.id -> UseLook.GETTING
    state.inUseListing == listing.id -> UseLook.IN_USE
    broken || state.usingId != null -> UseLook.OFF
    else -> UseLook.USE
}

// Tiles shown while the market loads: three rows
private const val SKELETON_TILES = 9

private val BAR_HEIGHT = RcDimens.ButtonHeight + 18.dp + 12.dp

// Use it (orange) and Make it mine, pinned over the tray
@Composable
private fun ActionBar(
    tray: Color,
    look: UseLook,
    progress: () -> Float,
    onUse: () -> Unit,
    onMakeItMine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to tray.copy(alpha = 0f), 0.28f to tray, 1f to tray))
            .padding(top = 18.dp)
            .navigationBarsPadding()
            .padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        UseButton(look, progress, onUse, Modifier.weight(1f))
        // The secondary button is raised: a plain card would vanish into the tray in light
        BarButton(stringResource(R.string.builder_make_it_mine), c.cardRaised, c.textPrimary, enabled = true, onClick = onMakeItMine, modifier = Modifier.weight(1f))
    }
}

// The button fills with the real download as the pack comes, then reads In use
@Composable
internal fun UseButton(look: UseLook, progress: () -> Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val filled by animateFloatAsState(if (look == UseLook.GETTING) progress() else 0f, tween(120), label = "useFill")
    val done = look == UseLook.IN_USE
    // Got it and put in use while the button was watched: one Confirm tick
    val haptics = LocalHapticFeedback.current
    val before = remember { arrayOf(look) }
    LaunchedEffect(look) {
        if (before[0] == UseLook.GETTING && look == UseLook.IN_USE) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        before[0] = look
    }
    BarButton(
        label = when (look) {
            UseLook.USE, UseLook.OFF, UseLook.GETTING -> stringResource(R.string.market_use_it)
            UseLook.IN_USE -> stringResource(R.string.market_in_use)
        },
        busy = look == UseLook.GETTING,
        container = if (done) c.cardRaised else c.accent,
        content = if (done) c.textSecondary else c.onAccent,
        enabled = look == UseLook.USE,
        onClick = onClick,
        modifier = modifier,
        icon = if (done) Icons.Rounded.Check else null,
        dim = look == UseLook.OFF,
        fill = { if (look == UseLook.GETTING) filled else 0f },
    )
}

// The shape of the app's 56 dp buttons. fill: how much of it is covered by the darker download colour (read in the
// draw phase, so a moving fill never recomposes it).
@Composable
internal fun BarButton(
    label: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dim: Boolean = false,
    fill: () -> Float = { 0f },
    // Waiting: a small spinner after the label
    busy: Boolean = false,
) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Row(
        modifier
            .rcPressScale(press)
            .height(RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (dim) container.copy(alpha = 0.4f) else container)
            .drawBehind {
                val f = fill()
                if (f > 0f) drawRect(c.onAccent.copy(alpha = 0.24f), size = Size(size.width * f.coerceAtMost(1f), size.height))
            }
            .rcButton(label, enabled = enabled, press = press, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (dim) content.copy(alpha = 0.6f) else content,
            maxLines = 1,
        )
        if (busy) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(Modifier.size(16.dp), color = content, trackColor = content.copy(alpha = 0.25f), strokeWidth = 2.dp)
        }
    }
}

// The stage's height follows the tray's scroll: scrolling up shrinks it before the tray moves, and the tray
// scrolling back to its top grows it again. One number, read only where it is drawn or laid out.
@Stable
internal class StageCollapse(private val maxPx: Float, initial: Float = 0f) {
    private var offset by mutableFloatStateOf(initial.coerceIn(0f, 1f) * maxPx)

    fun fraction(): Float = if (maxPx <= 0f) 0f else offset / maxPx

    // How far the stage has shrunk, in px; a tap on a tile drives it back to 0
    fun px(): Float = offset

    fun setPx(value: Float) {
        offset = value.coerceIn(0f, maxPx)
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy >= 0f || offset >= maxPx) return Offset.Zero
            val next = (offset - dy).coerceAtMost(maxPx)
            val used = next - offset
            offset = next
            return Offset(0f, -used)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy <= 0f || offset <= 0f) return Offset.Zero
            val next = (offset - dy).coerceAtLeast(0f)
            val used = offset - next
            offset = next
            return Offset(0f, used)
        }
    }
}

// ---- Previews ----

private fun sample(i: Int, name: String, frames: Int, sets: List<String> = emptyList(), publishedAt: Long = 0) = Listing(
    id = "listing-$i",
    name = name,
    idea = "",
    style = KitStyle.entries[i % KitStyle.entries.size],
    frames = frames,
    bytes = 400_000,
    stages = listOf(0f, 0.3f, 0.65f, 1f),
    stills = List(4) { "market/listing-$i/s$it.webp" },
    pack = "market/listing-$i/r1.doompet",
    revision = 1,
    handle = "maker.$i",
    creator = "0123456789abcdef",
    sets = sets,
    rank = 0,
    publishedAt = publishedAt,
)

private val SAMPLES = listOf(
    sample(0, "Moth vs Lamp", 24, listOf("bugs")),
    sample(1, "Tin robot", 12),
    sample(2, "The vase that wouldn't stop", 40, listOf("classics")),
    sample(3, "Bee dog", 18, listOf("bugs")),
    sample(4, "Toaster", 30),
    sample(5, "Cactus", 8, listOf("classics")),
    sample(6, "A very long name that does not fit on two lines at all", 20),
)

private val COLLECTIONS = listOf(MarketCollection("bugs", "Bugs", 1), MarketCollection("classics", "Classics", 2))

private const val DAY_MS = 24L * 60 * 60 * 1000

// Listings with use counts, so every pill shows somewhere: Hot gives three Hot and two New, Popular gives 12K, 2.4K,
// 999 and 51, Trending gives 2.5×, 2.2× and 1.3×. Toaster and Cactus are days old, so they read New where nothing else
// fits.
private val COUNTED = listOf(
    sample(0, "Moth vs Lamp", 24).copy(uses = 2_431, week = 40, lastWeek = 10, hot = 31.0),
    sample(1, "Tin robot", 12).copy(uses = 12_480, week = 30, lastWeek = 20, hot = 22.5),
    sample(2, "The vase that wouldn't stop", 40).copy(uses = 999, week = 12, lastWeek = 0, hot = 9.0),
    sample(3, "Bee dog", 18).copy(uses = 51, week = 5, lastWeek = 4, hot = 2.0),
    sample(4, "Toaster", 30, publishedAt = System.currentTimeMillis() - 2 * DAY_MS).copy(uses = 3, week = 3),
    sample(5, "Cactus", 8, publishedAt = System.currentTimeMillis() - DAY_MS),
    sample(6, "A very long name that does not fit on two lines at all", 20).copy(uses = 20, week = 2, lastWeek = 6, hot = 0.4),
)

// No shelves, so the sort's order reads straight across the grid
private fun countedState(sort: MarketSort) = MarketUiState(
    feed = MarketFeed.Ready(COUNTED, offline = false),
    sort = sort,
    selected = "listing-0",
    inUseListing = "listing-3",
)

@Composable
private fun PreviewMarket(
    dark: Boolean,
    state: MarketUiState,
    count: Int = 18,
    limit: Int = 30,
    collapse: Float = 0f,
    useProgress: Float = 0f,
) {
    val picture = ImageBitmap.imageResource(R.drawable.style_clay)
    // The app installs str's strings when it starts, which a preview never does; the pills and shelf names need them
    Strings.install(LocalContext.current)
    DoomPetTheme(darkTheme = dark) {
        MarketContent(
            state = state,
            count = count,
            limit = limit,
            paused = false,
            animate = false,
            useProgress = { useProgress },
            load = { _, _, _ -> picture },
            peek = { _, _ -> null },
            prepare = { _, _ -> null },
            onSelect = {},
            onChip = {},
            onThrow = {},
            onUse = {},
            onRetry = {},
            onOpen = {},
            onMakeItMine = {},
            onMake = {},
            onBack = {},
            initialCollapse = collapse,
        )
    }
}

private fun readyState(stageCount: Int = 18) = MarketUiState(
    feed = MarketFeed.Ready(SAMPLES, offline = false),
    collections = COLLECTIONS,
    selected = "listing-1",
    stageCount = stageCount,
    inUseListing = "listing-3",
)

@Preview(name = "Market, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketLightPreview() = PreviewMarket(dark = false, state = readyState())

@Preview(name = "Market, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketDarkPreview() = PreviewMarket(dark = true, state = readyState())

@Preview(name = "Market, shrunk stage, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketShrunkPreview() = PreviewMarket(dark = true, state = readyState(), collapse = 1f)

@Preview(name = "Market, dead, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketDeadPreview() = PreviewMarket(dark = false, state = readyState(stageCount = 30))

@Preview(name = "Market, offline, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketOfflinePreview() =
    PreviewMarket(dark = false, state = readyState().copy(feed = MarketFeed.Ready(SAMPLES.take(4), offline = true)))

@Preview(name = "Market, offline and empty, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketOfflineEmptyPreview() =
    PreviewMarket(dark = true, state = MarketUiState(feed = MarketFeed.Ready(emptyList(), offline = true)))

@Preview(name = "Market, empty, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketEmptyLightPreview() =
    PreviewMarket(dark = false, state = MarketUiState(feed = MarketFeed.Ready(emptyList(), offline = false)))

@Preview(name = "Market, empty, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketEmptyDarkPreview() =
    PreviewMarket(dark = true, state = MarketUiState(feed = MarketFeed.Ready(emptyList(), offline = false)))

@Preview(name = "Market, can't be used, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketBrokenPreview() =
    PreviewMarket(dark = true, state = readyState().copy(broken = setOf("listing-1"), error = MarketError.Broken))

@Preview(name = "Market, getting it, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketUsingPreview() = PreviewMarket(dark = false, state = readyState().copy(usingId = "listing-1"), useProgress = 0.45f)

@Preview(name = "Market, Hot, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketHotLightPreview() = PreviewMarket(dark = false, state = countedState(MarketSort.HOT))

@Preview(name = "Market, Hot, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketHotDarkPreview() = PreviewMarket(dark = true, state = countedState(MarketSort.HOT))

@Preview(name = "Market, Popular, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketPopularLightPreview() = PreviewMarket(dark = false, state = countedState(MarketSort.POPULAR))

@Preview(name = "Market, Popular, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketPopularDarkPreview() = PreviewMarket(dark = true, state = countedState(MarketSort.POPULAR))

@Preview(name = "Market, Trending, light", widthDp = 411, heightDp = 891)
@Composable
private fun MarketTrendingLightPreview() = PreviewMarket(dark = false, state = countedState(MarketSort.TRENDING))

@Preview(name = "Market, Trending, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketTrendingDarkPreview() = PreviewMarket(dark = true, state = countedState(MarketSort.TRENDING))
