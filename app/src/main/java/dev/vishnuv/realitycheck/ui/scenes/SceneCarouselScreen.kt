package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.ui.LocalPetFlight
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.DisposableEffect
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcClickable
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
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
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The Scenes screen: every scene as a card in a row that snaps, the centred one alive and the rest as stills, the
// door to making a scene, and the scene being made. A tap never changes the scene in use: a card at the side comes
// to the centre, the centred one opens its page, and only Use this scene picks it. Every scene shows healthy, as it
// starts, whatever today's count: this screen is for choosing, and Home is where the day shows.
@Composable
fun SceneCarouselScreen(
    scene: SceneRef,
    limit: Int,
    packs: List<InstalledPack>,
    // The frames each installed frame pack can show, by local id
    packFrames: Map<String, FrameRange>,
    // Test scenes, only in debug and profile builds
    labScenes: List<LabScene>,
    preview: suspend (SceneRef, Int) -> PreparedScene,
    // The scene whose page was just open: the row comes back to it, used or not
    focus: SceneRef?,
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
    // An unlisted scene in use when the row opens stays on it until the row is left, so Use this scene and Undo don't shift it
    val keep = remember { scene }
    val cards = remember(scene, packs, packFrames, labScenes, facts) { sceneCards(scene, packs, packFrames, labScenes, facts, keep) }
    val pager = rememberPagerState(initialPage = startPage(cards, focus)) { cards.size }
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
        limit = limit,
        making = making,
        resumes = resumes,
        revisionOf = { revisions[it.encode()] ?: 0 },
        live = { ref, revision ->
            // One prepare per scene and revision: a new lambda on every recomposition would build the scene again
            remember<suspend (Int) -> PreparedScene?>(ref, revision) { { px -> latestPreview(ref, px) } }
        },
        stillOf = { ref, px -> model.still(ref, HEALTHY, limit, px) },
        peekStill = model::peekStill,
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
    limit: Int,
    making: JobCard?,
    resumes: Int,
    revisionOf: (SceneRef) -> Int,
    live: @Composable (SceneRef, Int) -> suspend (Int) -> PreparedScene?,
    stillOf: suspend (SceneRef, Int) -> ImageBitmap?,
    peekStill: (SceneRef, Int) -> ImageBitmap?,
    onPickScene: (SceneRef) -> Unit,
    onOpenScene: (SceneRef) -> Unit,
    onMake: () -> Unit,
    onOpenJob: () -> Unit,
    onImport: () -> Unit,
    onMarket: () -> Unit,
    marketCount: Int?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val petFlight = LocalPetFlight.current
    val density = LocalDensity.current
    // A scene put in use from elsewhere (an import) or by Undo: the row goes to it
    val inUseRef = cards.firstOrNull { it.inUse }?.ref
    var followed by remember { mutableStateOf(inUseRef) }
    LaunchedEffect(inUseRef) {
        if (inUseRef != followed) {
            followed = inUseRef
            val page = cards.indexOfFirst { it.ref == inUseRef }
            if (page >= 0 && page != pager.currentPage) pager.animateScrollToPage(page)
        }
    }
    Column(Modifier.safeDrawingPadding()) {
        RcTopBar(
            title = "",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.minimumInteractiveComponentSize()) },
            action = { RcIconButton(Icons.Rounded.Download, stringResource(R.string.scene_kit_import_a_scene), onImport, Modifier.minimumInteractiveComponentSize()) },
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RcLargeTitle(stringResource(R.string.home_scenes), Modifier.rcContentWidth())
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
                    // The cards either side stay composed, so a short swipe brings back cards already drawn
                    beyondViewportPageCount = 1,
                ) { page ->
                    val card = cards[page]
                    val revision = revisionOf(card.ref)
                    val tap = cardTap(page, pager.currentPage)
                    SceneCardView(
                        card = card,
                        tapLabel = if (tap == CardTap.OPEN) stringResource(R.string.scene_carousel_try, card.name) else stringResource(R.string.scene_carousel_show, card.name),
                        art = {
                            // One scene moves at a time, once the row has stopped on it; a swipe past starts no
                            // decoding. The card's still is always there, over the live scene, and steps aside only
                            // once the live scene has drawn, so a card never flashes empty while the row moves.
                            val settled = page == pager.settledPage
                            if (card.inUse) DisposableEffect(card.ref) { onDispose { petFlight.cardGone(card.ref) } }
                            var ready by remember(settled) { mutableStateOf(false) }
                            var liveDrawn by remember(settled) { mutableStateOf(false) }
                            LaunchedEffect(ready) {
                                if (ready) {
                                    // The scene is set on the frame after prepare returns, and drawn on the next
                                    withFrameNanos { }
                                    withFrameNanos { }
                                    liveDrawn = true
                                }
                            }
                            if (settled) {
                                val prepareLive = live(card.ref, revision)
                                val prepare = remember<suspend (Int) -> PreparedScene?>(prepareLive) {
                                    { px ->
                                        delay(SETTLE_MS)
                                        prepareLive(px).also { ready = true }
                                    }
                                }
                                Stage(
                                    prepare = prepare,
                                    count = HEALTHY,
                                    limit = limit,
                                    dead = false,
                                    description = card.name,
                                    petY = PET_Y,
                                    petSize = PET_SIZE,
                                    modifier = Modifier.fillMaxSize(),
                                    edge = RcTheme.colors.tile,
                                )
                            }
                            StillArt(card.ref, revision, resumes, stillOf, peekStill, hidden = settled && liveDrawn)
                        },
                        // The scene in use, centred: where Home's pet flies to and from (PetFlight). Its art waits
                        // while the pet is in the air.
                        artModifier = Modifier
                            .graphicsLayer { alpha = if (petFlight.hidesCard(card.ref)) 0f else 1f }
                            .then(
                                if (!card.inUse) Modifier
                                else Modifier.onGloballyPositioned { coords ->
                                    if (card.inUse && page == pager.currentPage) {
                                        val at = coords.positionInRoot()
                                        val pet = with(density) { PET_SIZE.toPx() }
                                        val left = at.x + (coords.size.width - pet) / 2f
                                        val top = at.y + coords.size.height - with(density) { 6.dp.toPx() } - pet
                                        petFlight.cardAt(card.ref, Rect(left, top, left + pet, top + pet))
                                    } else petFlight.cardGone(card.ref)
                                },
                            ),
                        onTap = {
                            when (cardTap(page, pager.currentPage)) {
                                CardTap.OPEN -> onOpenScene(card.ref)
                                CardTap.SLIDE -> scope.launch { pager.animateScrollToPage(page) }
                            }
                        },
                    )
                }
            }
            Dots(cards, pager.currentPage)
            cards.getOrNull(pager.currentPage)?.let { card ->
                BoxWithConstraints(Modifier.rcContentWidth().padding(top = 12.dp)) {
                    val use: @Composable (Modifier) -> Unit = { modifier ->
                        if (card.inUse) {
                            RcSecondaryButton(stringResource(R.string.market_in_use), {}, modifier, enabled = false, icon = Icons.Rounded.Check)
                        } else {
                            RcAccentButton(stringResource(R.string.ready_use_this_scene), { onPickScene(card.ref) }, modifier)
                        }
                    }
                    val tryIt: @Composable (Modifier) -> Unit = { modifier ->
                        RcSecondaryButton(stringResource(R.string.scene_carousel_try_and_change), { onOpenScene(card.ref) }, modifier)
                    }
                    val sides = Modifier.padding(horizontal = RcDimens.ScreenPadding)
                    if (stackSceneButtons(maxWidth.value, LocalDensity.current.fontScale)) {
                        Column(sides, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            use(Modifier.fillMaxWidth())
                            tryIt(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(sides, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            use(Modifier.weight(1f))
                            tryIt(Modifier.weight(1f))
                        }
                    }
                }
            }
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
    // What a tap does here, for TalkBack
    tapLabel: String,
    art: @Composable () -> Unit,
    onTap: () -> Unit,
    artModifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(30.dp)
    val label = "${card.name}, ${card.kind}" + if (card.inUse) stringResource(R.string.market_tiles_in_use) else ""
    val press = rememberRcPress()
    Box(
        Modifier
            .rcPressScale(press)
            .width(CARD_W)
            .height(CARD_H)
            .then(if (c.isDark) Modifier else Modifier.shadow(6.dp, shape, clip = false, ambientColor = SOFT_SHADOW, spotColor = SOFT_SHADOW))
            .clip(shape)
            .background(c.tile)
            .border(if (card.inUse) 2.5.dp else 1.dp, if (card.inUse) c.ring else c.tileLine, shape),
    ) {
        // The whole card is one button. The chip sits beside this, not inside it.
        Column(
            Modifier
                .fillMaxSize()
                .rcClickable(press, onClickLabel = tapLabel, onClick = onTap)
                .clearAndSetSemantics {
                    contentDescription = label
                    if (card.inUse) selected = true
                },
        ) {
            Box(Modifier.fillMaxWidth().height(STAGE_H).then(artModifier)) { art() }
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
                    .background(c.selected)
                    .padding(start = 9.dp, end = 12.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onSelected, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.market_in_use), style = MaterialTheme.typography.labelMedium, color = c.onSelected)
            }
        }
    }
}

// A scene that isn't centred: its picture as it starts, in the same light as the live one.
// The light fades to the card, not the page.
@Composable
private fun StillArt(
    ref: SceneRef,
    revision: Int,
    resumes: Int,
    stillOf: suspend (SceneRef, Int) -> ImageBitmap?,
    // The still last drawn for this scene and size, if it is still kept: shown at once, before stillOf answers
    peekStill: (SceneRef, Int) -> ImageBitmap?,
    // The live scene is drawn over it: kept composed, only not drawn
    hidden: Boolean,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val px = with(density) { PET_SIZE.roundToPx() }.coerceAtLeast(1)
    val petPx = with(density) { PET_SIZE.toPx() }
    val petYPx = with(density) { PET_Y.toPx() }
    val stops = spotlight(c.stagePool, c.tile, c.isDark)
    // Asked for once per scene, size, revision and return to the screen; nothing asks again by itself. A scene that
    // fails shows no picture.
    val drawn by produceState(peekStill(ref, px)?.let { DrawnStill(px, it) }, ref, px, revision, resumes) {
        value = stillOf(ref, px)?.let { DrawnStill(px, it) }
    }
    val still = drawn?.takeIf { it.px == px }?.image
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .drawBehind {
                val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, false))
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
            .clearAndSetSemantics { contentDescription = str(R.string.scene_carousel_scene_of, current + 1, cards.size) },
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (yours > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DotLabel(stringResource(R.string.scene_carousel_yours))
                repeat(yours) { Dot(it == current) }
            }
        }
        if (builtIn > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(builtIn) { Dot(yours + it == current) }
                DotLabel(stringResource(R.string.scene_carousel_built_in))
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
    val press = rememberRcPress()
    Column(
        modifier
            .rcPressScale(press)
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .rcClickable(press, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(44.dp).background(c.badge, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = c.onBadge, modifier = Modifier.size(24.dp))
        }
        Column {
            Text(stringResource(R.string.app_limit_make_your_own), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                stringResource(R.string.scene_carousel_with_our_ai_or_free),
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
        count == null || count <= 0 -> if (compact) stringResource(R.string.scene_carousel_checked_scenes) else stringResource(R.string.scene_carousel_scenes_each_checked_by_a)
        compact -> if (count == 1) stringResource(R.string.scene_carousel_1_scene) else stringResource(R.string.scene_carousel_scenes, count)
        count == 1 -> stringResource(R.string.scene_carousel_1_scene_checked_by_a)
        else -> stringResource(R.string.scene_carousel_scenes_each_checked_by_a_2, count)
    }
    val press = rememberRcPress()
    Column(
        modifier
            .rcPressScale(press)
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .rcClickable(press, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        MarketPile(pile)
        Column {
            Text(stringResource(R.string.market_stage_market), style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val press = rememberRcPress()
    Column(
        modifier
            .rcPressScale(press)
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .rcClickable(press, onClick = onClick)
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
                Box(Modifier.size(44.dp).background(c.badge, CircleShape), contentAlignment = Alignment.Center) {
                    Text(
                        job.words.trim().take(1).uppercase().ifEmpty { "•" },
                        style = MaterialTheme.typography.titleMedium,
                        color = c.onBadge,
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
            Text(stringResource(R.string.waiting_being_made), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                if (job.framesTotal > 0) stringResource(R.string.import_dialogs_frame_of, job.framesDone, job.framesTotal) else stringResource(R.string.scene_carousel_getting_started),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            RcProgressBar(if (job.framesTotal > 0) job.framesDone / job.framesTotal.toFloat() else 0f)
        }
    }
}

// Every scene here is shown at this count
private const val HEALTHY = 0

// How long the row must rest on a card before its scene starts to decode
private const val SETTLE_MS = 200L

private class DrawnStill(val px: Int, val image: ImageBitmap)

private val CARD_W: Dp = 236.dp
private val CARD_H: Dp = 392.dp
private val STAGE_H: Dp = 300.dp
/** How big a card draws its scene; Home warms the in-use scene's still at this size, for the pet's flight. */
val CARD_PET_SIZE: Dp = 228.dp
private val PET_SIZE: Dp = CARD_PET_SIZE
// The pet's middle: its bottom sits 6 dp above the stage's floor
private val PET_Y: Dp = STAGE_H - 6.dp - PET_SIZE / 2
private val SOFT_SHADOW = Color(0x0F141418)

// ---- Previews ----

@Composable
private fun PreviewScreen(dark: Boolean, limit: Int, yours: Boolean, job: Boolean) {
    val sample = ImageBitmap.imageResource(R.drawable.style_cartoon)
    DoomPetTheme(darkTheme = dark) {
        val built = listOf(stringResource(R.string.scene_carousel_cat), stringResource(R.string.scene_carousel_dog), stringResource(R.string.scene_carousel_bunny), stringResource(R.string.scene_carousel_panda), stringResource(R.string.scene_carousel_car)).mapIndexed { i, name ->
            SceneCard(SceneRef.BuiltIn(name.uppercase()), name, stringResource(R.string.scene_carousel_built_in), SceneGroup.BUILT_IN, inUse = !yours && i == 0)
        }
        val mine = if (yours) {
            listOf(
                SceneCard(SceneRef.Installed("a"), stringResource(R.string.scene_carousel_tin_robot), stringResource(R.string.scene_carousel_pixel_art_30_frames), SceneGroup.YOURS, inUse = true),
                SceneCard(SceneRef.Installed("b"), stringResource(R.string.scene_carousel_a_very_long_name_that), stringResource(R.string.scene_carousel_clay_12_frames), SceneGroup.YOURS, inUse = false),
            )
        } else {
            emptyList()
        }
        val cards = mine + built
        Box(Modifier.background(RcTheme.colors.background)) {
            CarouselContent(
                cards = cards,
                pager = rememberPagerState(initialPage = startPage(cards)) { cards.size },
                limit = limit,
                making = if (job) JobCard("j", 12, 20, null, stringResource(R.string.scene_carousel_a_balloon)) else null,
                resumes = 0,
                revisionOf = { 1 },
                live = { _, _ -> { null } },
                stillOf = { _, _ -> sample },
                peekStill = { _, _ -> sample },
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
private fun MarketDoorNarrowPreview() = PreviewScreen(dark = false, limit = 30, yours = true, job = true)

@Preview(name = "Market door, three cards, 411 dp, dark", widthDp = 411, heightDp = 891)
@Composable
private fun MarketDoorWideDarkPreview() = PreviewScreen(dark = true, limit = 30, yours = false, job = true)

@Preview(name = "Alive, light, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun AliveLightPreview() = PreviewScreen(dark = false, limit = 30, yours = true, job = true)

@Preview(name = "Alive, dark, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun AliveDarkPreview() = PreviewScreen(dark = true, limit = 30, yours = true, job = true)

@Preview(name = "No packs, light", widthDp = 360, heightDp = 800)
@Composable
private fun NoPacksLightPreview() = PreviewScreen(dark = false, limit = 30, yours = false, job = false)

@Preview(name = "No packs, dark, with a job", widthDp = 360, heightDp = 800)
@Composable
private fun NoPacksDarkPreview() = PreviewScreen(dark = true, limit = 30, yours = false, job = true)
