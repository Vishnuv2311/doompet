package dev.vishnuv.realitycheck.ui.market

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.vishnuv.realitycheck.market.LIGHT
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketCollection
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketFeed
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
    LaunchedEffect(Unit) { model.open(count, limit, animate) }
    LaunchedEffect(count, limit) { model.bind(count, limit) }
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
            Toast.makeText(context, "It takes over at the next reel.", Toast.LENGTH_SHORT).show()
        }
    }
    // Remembered, so a change of state hands the content the same functions and a skipped part stays skipped
    val load: suspend (Listing, Int, Int) -> ImageBitmap? = remember(model) { { l, stage, px -> model.still(l, stage, px) } }
    val peek = remember(model) { { l: Listing, stage: Int -> model.peekStill(l, stage) } }
    val prepare: suspend (String, Int) -> PreparedScene? = remember(model) { { id, px -> model.prepareScene(id, px) } }
    val onSelect = remember(model) { { id: String -> model.select(id) } }
    val onChip = remember(model) { { id: String -> model.setChip(id) } }
    val onThrow = remember(model) { { model.throwOne() } }
    val onUse = remember(model) { { model.use() } }
    val onRetry = remember(model) { { model.retry() } }
    // The download's progress is read only where it is drawn (the Use button), never here
    val progress = model.useProgress.collectAsStateWithLifecycle()
    val useProgress = remember(progress) { { progress.value } }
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
        onThrow = onThrow,
        onUse = onUse,
        onRetry = onRetry,
        onOpen = onOpen,
        onMakeItMine = { mineId = it.id },
        onMake = onMake,
        onBack = onBack,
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
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onMakeItMine: (Listing) -> Unit,
    onMake: () -> Unit,
    onBack: () -> Unit,
    initialCollapse: Float = 0f,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val collapse = remember { StageCollapse(with(density) { COLLAPSE_DP.dp.toPx() }, initialCollapse) }
    val fraction = remember(collapse) { collapse::fraction }
    val visible = remember(state.feed, state.chip, state.hidden) { state.visible() }
    val listing = visible.firstOrNull { it.id == state.selected }
    val chips = remember(state.collections) { chipsFor(state.collections) }
    val tray = if (c.isDark) c.tile else c.card
    val trayShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val barPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val selectedBroken = listing != null && listing.id in state.broken
    val notice = notice(state, selectedBroken)

    Box(Modifier.fillMaxSize().background(c.background).nestedScroll(collapse.connection)) {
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
                    MarketChips(chips, state.chip, onChip, Modifier.padding(top = 10.dp, bottom = 2.dp))
                    if (notice != null) {
                        ErrorLine(notice, if (notice == CANT_REACH) onRetry else null)
                    }
                    when {
                        state.feed is MarketFeed.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).clearAndSetSemantics { contentDescription = "Loading the market" },
                                color = c.textPrimary,
                                trackColor = c.textTertiary,
                                strokeWidth = 2.dp,
                            )
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = BAR_HEIGHT + barPad + 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(visible, key = { it.id }) { item ->
                                MarketTile(
                                    listing = item,
                                    count = count,
                                    limit = limit,
                                    selected = item.id == state.selected,
                                    inUse = item.id == state.inUseListing,
                                    load = load,
                                    onClick = { onSelect(item.id) },
                                    modifier = Modifier.animateItem(),
                                )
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
    }
}

internal const val CANT_REACH = "Can't reach the market."
internal const val GONE = "This scene isn't in the market any more."
internal const val BROKEN = "This scene can't be used."

// The one line under the chips, if there is something to say. Gone and broken are about the scene on the stage.
internal fun notice(state: MarketUiState, selectedBroken: Boolean): String? = when {
    state.error == MarketError.Gone -> GONE
    selectedBroken || state.error == MarketError.Broken -> BROKEN
    state.offline -> CANT_REACH
    else -> null
}

// All, the collections in the config's order, Light on battery
internal fun chipsFor(collections: List<MarketCollection>): List<MarketChip> =
    listOf(MarketChip(ALL, "All")) + collections.map { MarketChip(it.id, it.label) } + MarketChip(LIGHT, "Light on battery")

// How the Use it button reads
internal enum class UseLook { USE, GETTING, IN_USE, OFF }

internal fun useLook(state: MarketUiState, listing: Listing, broken: Boolean): UseLook = when {
    // Only the listing being fetched reads "Getting it"; while one is, no other can be used
    state.usingId == listing.id -> UseLook.GETTING
    state.inUseListing == listing.id -> UseLook.IN_USE
    broken || state.usingId != null -> UseLook.OFF
    else -> UseLook.USE
}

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
        BarButton("Make it mine", c.cardRaised, c.textPrimary, enabled = true, onClick = onMakeItMine, modifier = Modifier.weight(1f))
    }
}

// The button fills with the real download as the pack comes, then reads In use
@Composable
internal fun UseButton(look: UseLook, progress: () -> Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val filled by animateFloatAsState(if (look == UseLook.GETTING) progress() else 0f, tween(120), label = "useFill")
    val done = look == UseLook.IN_USE
    BarButton(
        label = when (look) {
            UseLook.USE, UseLook.OFF -> "Use it"
            UseLook.GETTING -> "Getting it"
            UseLook.IN_USE -> "In use"
        },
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
) {
    val c = RcTheme.colors
    Row(
        modifier
            .height(RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (dim) container.copy(alpha = 0.4f) else container)
            .drawBehind {
                val f = fill()
                if (f > 0f) drawRect(c.onAccent.copy(alpha = 0.24f), size = Size(size.width * f.coerceAtMost(1f), size.height))
            }
            .rcButton(label, enabled = enabled, onClick = onClick)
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
    }
}

// The stage's height follows the tray's scroll: scrolling up shrinks it before the tray moves, and the tray
// scrolling back to its top grows it again. One number, read only where it is drawn or laid out.
@Stable
internal class StageCollapse(private val maxPx: Float, initial: Float = 0f) {
    private var offset by mutableFloatStateOf(initial.coerceIn(0f, 1f) * maxPx)

    fun fraction(): Float = if (maxPx <= 0f) 0f else offset / maxPx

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

private fun sample(i: Int, name: String, frames: Int, sets: List<String> = emptyList()) = Listing(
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
    publishedAt = 0,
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
