package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The Scenes screen: every scene as a card in a row that snaps, the one in use alive and the rest as stills, the
// door to making a scene, and the scene being made.
@Composable
fun SceneCarouselScreen(
    scene: SceneRef,
    count: Int,
    limit: Int,
    packs: List<InstalledPack>,
    // The frames each installed frame pack can show, by local id
    packFrames: Map<String, FrameRange>,
    // Test scenes, only in debug and profile builds
    labScenes: List<LabScene>,
    preview: suspend (SceneRef, Int) -> PreparedScene,
    onPickScene: (SceneRef) -> Unit,
    onOpenScene: (SceneRef) -> Unit,
    onMake: () -> Unit,
    onOpenJob: () -> Unit,
    onImport: () -> Unit,
    // The market: its door shows how many scenes are in it (null until the list is known)
    onMarket: () -> Unit,
    marketCount: Int?,
    onBack: () -> Unit,
    model: ScenesViewModel = hiltViewModel(),
) {
    val facts by model.facts.collectAsStateWithLifecycle()
    val making by model.making.collectAsStateWithLifecycle()
    val cards = remember(scene, packs, packFrames, labScenes, facts) { sceneCards(scene, packs, packFrames, labScenes, facts) }
    val pager = rememberPagerState(initialPage = startPage(cards)) { cards.size }
    // A pack's revision changes when a remake or fix replaces it under the same local id; it keys what is drawn
    val revisions = remember(packs) { packs.associate { SceneRef.Installed(it.localId).encode() to it.manifest.revision } }
    // Goes up each time the screen comes back, so a still is asked for again after the detail screen changed it
    var resumes by remember { mutableIntStateOf(0) }
    LaunchedEffect(packs) { model.load(packs) }
    LaunchedEffect(Unit) { model.refreshMaking() }
    // The first resume is the screen's own start, which the first composition already covers
    var started by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!started) {
            started = true
            return@LifecycleEventEffect
        }
        resumes++
        // Facts are read once per scene; a link, job or remake may have changed while another screen was open
        pager.layoutInfo.visiblePagesInfo.forEach { page ->
            (cards.getOrNull(page.index)?.ref as? SceneRef.Installed)?.let { model.refreshFacts(it.localId) }
        }
    }
    val latestPreview by rememberUpdatedState(preview)
    CarouselContent(
        cards = cards,
        pager = pager,
        count = count,
        limit = limit,
        making = making,
        resumes = resumes,
        revisionOf = { revisions[it.encode()] ?: 0 },
        live = { ref, revision ->
            // One prepare per scene and revision: a new lambda on every recomposition would build the scene again
            remember<suspend (Int) -> PreparedScene?>(ref, revision) { { px -> latestPreview(ref, px) } }
        },
        stillOf = { ref, px -> model.still(ref, count, limit, px) },
        onPickScene = onPickScene,
        onOpenScene = onOpenScene,
        onMake = onMake,
        onOpenJob = onOpenJob,
        onImport = onImport,
        onMarket = onMarket,
        marketCount = marketCount,
        onBack = onBack,
    )
}

// The screen without its model, so previews can show it
@Composable
private fun CarouselContent(
    cards: List<SceneCard>,
    pager: PagerState,
    count: Int,
    limit: Int,
    making: JobCard?,
    resumes: Int,
    revisionOf: (SceneRef) -> Int,
    live: @Composable (SceneRef, Int) -> suspend (Int) -> PreparedScene?,
    stillOf: suspend (SceneRef, Int) -> ImageBitmap?,
    onPickScene: (SceneRef) -> Unit,
    onOpenScene: (SceneRef) -> Unit,
    onMake: () -> Unit,
    onOpenJob: () -> Unit,
    onImport: () -> Unit,
    onMarket: () -> Unit,
    marketCount: Int?,
    onBack: () -> Unit,
) {
    val dead = count >= limit.coerceAtLeast(1)
    Column(Modifier.safeDrawingPadding()) {
        RcTopBar(
            title = "",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, Modifier.minimumInteractiveComponentSize()) },
            action = { RcIconButton(Icons.Rounded.Download, "Import a scene", onImport, Modifier.minimumInteractiveComponentSize()) },
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RcLargeTitle("Scenes", Modifier.rcContentWidth())
            Spacer(Modifier.height(16.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = ((maxWidth - CARD_W) / 2).coerceAtLeast(0.dp)
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(CARD_W),
                    pageSpacing = 12.dp,
                    contentPadding = PaddingValues(start = side, end = side, top = 4.dp, bottom = 14.dp),
                    // The page count updates before this BoxWithConstraints content does, so right after a scene
                    // is added this can be asked for a page past the list it still holds
                    key = { cards.getOrNull(it)?.ref?.encode() ?: it },
                ) { page ->
                    val card = cards[page]
                    val revision = revisionOf(card.ref)
                    SceneCardView(
                        card = card,
                        count = count,
                        limit = limit,
                        dead = dead,
                        art = {
                            if (card.inUse) {
                                Stage(
                                    prepare = live(card.ref, revision),
                                    count = count,
                                    limit = limit,
                                    dead = dead,
                                    description = card.name,
                                    petY = PET_Y,
                                    petSize = PET_SIZE,
                                    modifier = Modifier.fillMaxSize(),
                                    edge = RcTheme.colors.tile,
                                )
                            } else {
                                StillArt(card.ref, count, limit, dead, revision, resumes, stillOf)
                            }
                        },
                        onPick = { onPickScene(card.ref) },
                        onOpen = { onOpenScene(card.ref) },
                    )
                }
            }
            Dots(cards, pager.currentPage)
            Text(
                "Tap a scene to use it. It takes over at the next reel.",
                style = MaterialTheme.typography.bodySmall,
                color = RcTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.rcContentWidth().padding(top = 10.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding),
            )
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.rcContentWidth().padding(horizontal = RcDimens.ScreenPadding).height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MakeCard(onMake, Modifier.weight(1f).fillMaxHeight())
                MarketCard(marketCount, compact = making != null, onClick = onMarket, modifier = Modifier.weight(1f).fillMaxHeight())
                if (making != null) JobCardView(making, onOpenJob, Modifier.weight(1f).fillMaxHeight())
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SceneCardView(
    card: SceneCard,
    count: Int,
    limit: Int,
    dead: Boolean,
    art: @Composable () -> Unit,
    onPick: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(30.dp)
    val label = "${card.name}, ${card.kind}" + if (card.inUse) ", in use" else ""
    Box(
        Modifier
            .width(CARD_W)
            .height(CARD_H)
            .then(if (c.isDark) Modifier else Modifier.shadow(6.dp, shape, clip = false, ambientColor = SOFT_SHADOW, spotColor = SOFT_SHADOW))
            .clip(shape)
            .background(c.tile)
            .border(if (card.inUse) 2.5.dp else 1.dp, if (card.inUse) c.textPrimary else c.tileLine, shape),
    ) {
        // The whole card picks the scene. The options button and the chip sit beside this, not inside it, so
        // TalkBack finds one button for the card and one for its options.
        Column(
            Modifier
                .fillMaxSize()
                // The scene in use has nothing to pick; it says so instead of offering an action that does nothing
                .then(if (card.inUse) Modifier else Modifier.clickable(onClickLabel = "Use ${card.name}", role = Role.Button, onClick = onPick))
                .clearAndSetSemantics {
                    contentDescription = label
                    if (card.inUse) selected = true
                },
        ) {
            Box(Modifier.fillMaxWidth().height(STAGE_H)) { art() }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Text(
                    card.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    card.kind,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (card.inUse) {
            Row(
                Modifier
                    .padding(start = 14.dp, top = 14.dp)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(c.ink)
                    .padding(start = 9.dp, end = 12.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onInk, modifier = Modifier.size(14.dp))
                Text("In use", style = MaterialTheme.typography.labelMedium, color = c.onInk)
            }
        }
        if (card.hasOptions) {
            RcIconButton(
                Icons.Rounded.MoreHoriz,
                "${card.name}: options",
                onOpen,
                Modifier.align(Alignment.TopEnd).padding(2.dp),
                container = c.tile,
            )
        }
    }
}

// A scene that isn't in use: its picture at today's count, in the same light as the live one (cold when dead).
// The light fades to the card, not the page.
@Composable
private fun StillArt(
    ref: SceneRef,
    count: Int,
    limit: Int,
    dead: Boolean,
    revision: Int,
    resumes: Int,
    stillOf: suspend (SceneRef, Int) -> ImageBitmap?,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val px = with(density) { PET_SIZE.roundToPx() }.coerceAtLeast(1)
    val petPx = with(density) { PET_SIZE.toPx() }
    val petYPx = with(density) { PET_Y.toPx() }
    val stops = spotlight(if (dead) c.stageCold else c.stagePool, c.tile, c.isDark)
    // Asked for once per scene, count, size, revision and return to the screen; nothing asks again by itself. The
    // picture is kept with the count and limit it was drawn for and shown only while they are today's, so a pet
    // never stands happy in the cold light while the new one decodes. A scene that fails shows no picture.
    val drawn by produceState<DrawnStill?>(null, ref, count, limit, px, revision, resumes) {
        value = stillOf(ref, px)?.let { DrawnStill(count, limit, px, it) }
    }
    val still = drawn?.takeIf { it.count == count && it.limit == limit && it.px == px }?.image
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, dead))
                drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = spotRadius(petPx, size.width, c.isDark)))
            },
    ) {
        still?.let {
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(PET_SIZE),
            )
        }
    }
}

// "Yours" and its scenes, then the built-in ones and "Built in"; the current card's dot is ink and wide. A group
// with no cards loses its label.
@Composable
private fun Dots(cards: List<SceneCard>, current: Int) {
    val yours = cards.count { it.group == SceneGroup.YOURS }
    val builtIn = cards.size - yours
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clearAndSetSemantics { contentDescription = "Scene ${current + 1} of ${cards.size}" },
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (yours > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DotLabel("Yours")
                repeat(yours) { Dot(it == current) }
            }
        }
        if (builtIn > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(builtIn) { Dot(yours + it == current) }
                DotLabel("Built in")
            }
        }
    }
}

@Composable
private fun DotLabel(text: String) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = RcTheme.colors.textSecondary)

@Composable
private fun Dot(on: Boolean) {
    val c = RcTheme.colors
    Box(
        Modifier
            .size(width = if (on) 18.dp else 6.dp, height = 6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (on) c.textPrimary else c.textTertiary),
    )
}

@Composable
private fun MakeCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Column(
        modifier
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(44.dp).background(c.ink, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = c.onInk, modifier = Modifier.size(24.dp))
        }
        Column {
            Text("Make your own", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                "With our AI, or free with yours",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// The market's door: three small victims in a pile, its name and how many scenes it holds. The pile is sized from
// the card's width (the card is a third of the row when a job runs: about 67 dp inside at 360 dp, 84 dp at 411 dp),
// and beside a job card the caption is the short one.
@Composable
private fun MarketCard(count: Int?, compact: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val pile = listOf(R.drawable.style_cartoon, R.drawable.style_clay, R.drawable.style_pixel).map { ImageBitmap.imageResource(it) }
    val line = when {
        count == null || count <= 0 -> if (compact) "Checked scenes" else "Scenes, each checked by a person"
        compact -> if (count == 1) "1 scene" else "$count scenes"
        count == 1 -> "1 scene, checked by a person"
        else -> "$count scenes, each checked by a person"
    }
    Column(
        modifier
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        MarketPile(pile)
        Column {
            Text("Market", style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// Each picture overlaps the one before by 58% of its width, so the three together are 1.84 pictures wide: as
// wide as the card allows, up to 52 dp each. The pile is decoration, so TalkBack reads the words.
@Composable
private fun MarketPile(pile: List<ImageBitmap>) {
    Layout(
        content = {
            pile.forEach { image ->
                Image(image, contentDescription = null, contentScale = ContentScale.Fit)
            }
        },
        modifier = Modifier.fillMaxWidth().height(56.dp).clearAndSetSemantics { },
    ) { measurables, constraints ->
        val widest = 52.dp.roundToPx()
        val size = if (constraints.hasBoundedWidth) minOf(widest, (constraints.maxWidth / PILE_WIDTH_IN_PICTURES).toInt()) else widest
        val placeables = measurables.map { it.measure(Constraints.fixed(size, size)) }
        val step = (size * PILE_STEP).toInt()
        layout(if (constraints.hasBoundedWidth) constraints.maxWidth else size + step * 2, constraints.minHeight) {
            placeables.forEachIndexed { i, placeable -> placeable.placeRelative(i * step, 0) }
        }
    }
}

private const val PILE_STEP = 0.42f
private const val PILE_WIDTH_IN_PICTURES = 1f + 2 * PILE_STEP

// The scene being made: its photo (or the first letter of its words), a spinner, and how far it has got
@Composable
private fun JobCardView(job: JobCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Column(
        modifier
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (job.photo != null) {
                Image(
                    job.photo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(Modifier.size(44.dp).background(c.ink, CircleShape), contentAlignment = Alignment.Center) {
                    Text(
                        job.words.trim().take(1).uppercase().ifEmpty { "•" },
                        style = MaterialTheme.typography.titleMedium,
                        color = c.onInk,
                    )
                }
            }
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp).clearAndSetSemantics { },
                color = c.textPrimary,
                trackColor = c.textTertiary,
                strokeWidth = 2.dp,
            )
        }
        Column {
            Text("Being made", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                if (job.framesTotal > 0) "Frame ${job.framesDone} of ${job.framesTotal}" else "Getting started",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            RcProgressBar(if (job.framesTotal > 0) job.framesDone / job.framesTotal.toFloat() else 0f)
        }
    }
}

private class DrawnStill(val count: Int, val limit: Int, val px: Int, val image: ImageBitmap)

private val CARD_W: Dp = 236.dp
private val CARD_H: Dp = 392.dp
private val STAGE_H: Dp = 300.dp
private val PET_SIZE: Dp = 228.dp
// The pet's middle: its bottom sits 6 dp above the stage's floor
private val PET_Y: Dp = STAGE_H - 6.dp - PET_SIZE / 2
private val SOFT_SHADOW = Color(0x0F141418)

// ---- Previews ----

@Composable
private fun PreviewScreen(dark: Boolean, count: Int, limit: Int, yours: Boolean, job: Boolean) {
    val sample = ImageBitmap.imageResource(R.drawable.style_cartoon)
    DoomPetTheme(darkTheme = dark) {
        val built = listOf("Cat", "Dog", "Bunny", "Panda", "Car").mapIndexed { i, name ->
            SceneCard(SceneRef.BuiltIn(name.uppercase()), name, "Built in", SceneGroup.BUILT_IN, inUse = !yours && i == 0, hasOptions = false)
        }
        val mine = if (yours) {
            listOf(
                SceneCard(SceneRef.Installed("a"), "Tin robot", "Pixel art · 30 frames", SceneGroup.YOURS, inUse = true, hasOptions = true),
                SceneCard(SceneRef.Installed("b"), "A very long name that does not fit on one line", "Clay · 12 frames", SceneGroup.YOURS, inUse = false, hasOptions = true),
            )
        } else {
            emptyList()
        }
        val cards = mine + built
        Box(Modifier.background(RcTheme.colors.background)) {
            CarouselContent(
                cards = cards,
                pager = rememberPagerState(initialPage = startPage(cards)) { cards.size },
                count = count,
                limit = limit,
                making = if (job) JobCard("j", 12, 20, null, "a balloon") else null,
                resumes = 0,
                revisionOf = { 1 },
                live = { _, _ -> { null } },
                stillOf = { _, _ -> sample },
                onPickScene = {},
                onOpenScene = {},
                onMake = {},
                onOpenJob = {},
                onImport = {},
                onMarket = {},
                marketCount = 9,
                onBack = {},
            )
        }
    }
}

@Preview(name = "Market door, three cards, 360 dp", widthDp = 360, heightDp = 800)
@Composable
private fun MarketDoorNarrowPreview() = PreviewScreen(dark = false, count = 12, limit = 30, yours = true, job = true)

@Preview(name = "Market door, three cards, 411 dp, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketDoorWideDarkPreview() = PreviewScreen(dark = true, count = 12, limit = 30, yours = false, job = true)

@Preview(name = "Alive, light, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun AliveLightPreview() = PreviewScreen(dark = false, count = 12, limit = 30, yours = true, job = true)

@Preview(name = "Alive, dark, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun AliveDarkPreview() = PreviewScreen(dark = true, count = 12, limit = 30, yours = true, job = true)

@Preview(name = "Dead, light", widthDp = 360, heightDp = 800)
@Composable
private fun DeadLightPreview() = PreviewScreen(dark = false, count = 30, limit = 30, yours = true, job = false)

@Preview(name = "Dead, dark", widthDp = 360, heightDp = 800)
@Composable
private fun DeadDarkPreview() = PreviewScreen(dark = true, count = 30, limit = 30, yours = true, job = false)

@Preview(name = "No packs, light", widthDp = 360, heightDp = 800)
@Composable
private fun NoPacksLightPreview() = PreviewScreen(dark = false, count = 12, limit = 30, yours = false, job = false)

@Preview(name = "No packs, dark, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun NoPacksDarkPreview() = PreviewScreen(dark = true, count = 12, limit = 30, yours = false, job = true)
