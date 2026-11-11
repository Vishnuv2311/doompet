package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.market.MarketChip
import dev.vishnuv.realitycheck.market.VisitAsk
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.market.MarketChipPill
import dev.vishnuv.realitycheck.ui.market.MarketTip
import dev.vishnuv.realitycheck.ui.market.PetAskBubble
import dev.vishnuv.realitycheck.ui.market.SceneMarketViewModel
import dev.vishnuv.realitycheck.ui.market.SceneShareSheet
import java.time.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.Build
import androidx.compose.ui.res.stringResource
import dev.vishnuv.realitycheck.R
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.endingOf
import dev.vishnuv.realitycheck.ui.home.stageDescription
import dev.vishnuv.realitycheck.ui.market.ItsDay
import dev.vishnuv.realitycheck.ui.market.ReelStage
import dev.vishnuv.realitycheck.ui.market.STAGE_PAGE_DP
import dev.vishnuv.realitycheck.ui.market.STAGE_VICTIM_Y_DP
import dev.vishnuv.realitycheck.ui.market.SceneMarketSection
import dev.vishnuv.realitycheck.ui.market.VICTIM_DP
import dev.vishnuv.realitycheck.ui.market.countAfterScroll
import dev.vishnuv.realitycheck.ui.market.previewLimit
import dev.vishnuv.realitycheck.ui.market.rememberAnimationsOn
import dev.vishnuv.realitycheck.ui.market.stageCountAfterThrow
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// A scene's page, for every scene: try it on the shared stage (Throw one, its day, on a reel), change what can be
// changed, then Use this scene. It starts healthy, whatever today's count, and only the page's own controls move it;
// today's real count is neither shown nor changed. A scene that is gone (deleted from
// elsewhere, or restored after the process died) pops back.
@Composable
fun SceneDetailScreen(
    ref: SceneRef,
    limit: Int,
    inUse: Boolean,
    packs: List<InstalledPack>,
    packsLoaded: Boolean,
    // The frames each installed frame pack can show, by local id
    packFrames: Map<String, FrameRange>,
    // Test scenes, only in debug and profile builds
    labScenes: List<LabScene>,
    // Whether the test scenes have been listed yet; a restored detail of one waits for that
    labLoaded: Boolean,
    livingAlwaysOn: Boolean,
    onLivingAlwaysOn: (Boolean) -> Unit,
    preview: suspend (SceneRef, Int) -> PreparedScene,
    onUse: () -> Unit,
    onShare: (String) -> Unit,
    onSave: (String) -> Unit,
    onFix: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    // Opens a market listing's page (the chip's "See it")
    onOpenListing: (String) -> Unit = {},
    model: ScenesViewModel = hiltViewModel(),
) {
    val currentOnBack by rememberUpdatedState(onBack)
    // Deleting empties the pack list too, which also asks to leave: only the first leaving counts
    var left by remember { mutableStateOf(false) }
    val leave = {
        if (!left) {
            left = true
            currentOnBack()
        }
    }
    val localId = (ref as? SceneRef.Installed)?.localId
    val gone = when (ref) {
        is SceneRef.BuiltIn -> SceneChoice.entries.none { it.ref == ref }
        is SceneRef.Installed -> packsLoaded && packs.none { it.localId == ref.localId }
        is SceneRef.Lab -> labLoaded && labScenes.none { it.id == ref.id }
    }
    LaunchedEffect(gone) { if (gone) leave() }

    val facts by model.facts.collectAsState()
    val fact = localId?.let { facts[it] }
    val card = remember(ref, packs, packFrames, labScenes, facts) {
        sceneCards(ref, packs, packFrames, labScenes, facts).firstOrNull { it.ref == ref }
    }
    // The job behind it may have moved on (a remake finished or failed) while another screen was in front
    // This screen's model may have read nothing yet: load reads only the scenes it doesn't know, then the refresh
    // brings this one up to date
    if (localId != null) LifecycleResumeEffect(localId, packs) {
        model.load(packs)
        model.refreshFacts(localId)
        onPauseOrDispose {}
    }
    if (gone || card == null) {
        Box(Modifier.fillMaxSize())
        return
    }

    val builtInRange by produceState<FrameRange?>(null, ref) { value = (ref as? SceneRef.BuiltIn)?.let { model.builtInRange(it) } }
    val stages by produceState(emptyList<Float>(), ref) { value = model.stageStarts(ref) }
    val range = when (ref) {
        is SceneRef.Lab -> labScenes.firstOrNull { it.id == ref.id }?.range
        is SceneRef.Installed -> packFrames[ref.localId]
        is SceneRef.BuiltIn -> builtInRange
    }
    // Read once; the slider then holds the value it is moved to
    var framesShown by remember(ref) { mutableStateOf<Int?>(null) }
    var framesLoaded by remember(ref) { mutableStateOf(false) }
    LaunchedEffect(ref) {
        framesShown = model.framesShown(ref)
        framesLoaded = true
    }

    // The page's own count, 0 to its day's limit: the user's, but at most 30, so the end is a few taps away
    val dayLimit = previewLimit(limit)
    var tried by rememberSaveable(ref.encode()) { mutableIntStateOf(0) }
    var reel by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    // Goes up when Frames shown has been saved, so the stage is built again with it
    var framesSaved by remember(ref) { mutableIntStateOf(0) }
    // Whether the confirm is open, and whether it names a remake (the copy itself is made from the facts as they are)
    var confirming by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var namesRemake by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    // Whether the confirm says the scene is in the market; the market's line when taking it out failed
    var listed by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var deleteProblem by remember(ref) { mutableStateOf<String?>(null) }
    var checking by remember(ref) { mutableStateOf(false) }
    var reporting by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val stage = remember<suspend (Int) -> PreparedScene?>(ref, preview, framesSaved) { { px -> preview(ref, px) } }
    val askToDelete = {
        if (localId != null && !checking) {
            checking = true
            deleteProblem = null
            scope.launch {
                try {
                    // Named only if the remake is still running, not one that failed. When that can't be
                    // read in time, a linked remake is named: better to warn than to lose one unwarned.
                    namesRemake = fact?.remakeRunning == true &&
                        (withTimeoutOrNull(REMAKE_CHECK_MS) { runCatching { model.remakeIsRunning(localId) }.getOrNull() } ?: true)
                    listed = model.isListed(localId)
                    confirming = true
                } finally {
                    checking = false
                }
            }
        }
    }
    // A Make it mine copy credits the listing it came from
    val credit by produceState<String?>(null, localId) { value = localId?.let { model.credit(it) } }

    // The market card's own view model (same key), for the chip, the pet's question and the Share sheet
    val marketModel: SceneMarketViewModel? = if (localId != null) hiltViewModel(key = "market-scene:$localId") else null
    val noChip = remember { MutableStateFlow<MarketChip?>(null) }
    val chip by (marketModel?.chip ?: noChip).collectAsStateWithLifecycle()
    // Decided once per visit, when the chip is first known: the pet asks (at most once a day) or the Share tip shows
    // (once ever)
    var askDecided by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var asking by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var tip by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var sharing by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    LaunchedEffect(chip != null) {
        val now = chip ?: return@LaunchedEffect
        if (askDecided || marketModel == null) return@LaunchedEffect
        askDecided = true
        when (marketModel.visitAsk(now, LocalDate.now().toString())) {
            VisitAsk.PET -> asking = true
            VisitAsk.TIP -> tip = true
            VisitAsk.NONE -> Unit
        }
    }

    SceneDetailContent(
        name = card.name,
        ending = endingOf(ref),
        kind = detailKind(card, fact),
        count = tried,
        limit = dayLimit,
        reel = reel,
        stages = stages,
        inUse = inUse,
        installed = localId != null,
        canFix = fact?.canFix == true,
        canReport = fact?.ourAi == true,
        range = range,
        framesShown = framesShown,
        framesLoaded = framesLoaded,
        livingAlwaysOn = livingAlwaysOn,
        confirm = if (confirming) deleteCopy(card.name, fact?.copy(remakeRunning = namesRemake), listed) else null,
        prepare = stage,
        onUse = onUse,
        onCount = { tried = it },
        onReel = { reel = it },
        onThrow = { tried = stageCountAfterThrow(tried, dayLimit) },
        onScroll = { tried = countAfterScroll(tried, dayLimit) },
        // Share opens the sheet with the market first; the file is sent from there
        onShare = { if (localId != null) sharing = true },
        onSave = { localId?.let(onSave) },
        onFix = { localId?.let(onFix) },
        onFramesShown = { frames ->
            framesShown = frames
            model.setFramesShown(ref, frames) { framesSaved++ }
        },
        onLivingAlwaysOn = onLivingAlwaysOn,
        onReport = { reporting = true },
        onDeleteClick = { askToDelete() },
        onKeep = { confirming = false },
        onGo = {
            if (!left && !checking) {
                confirming = false
                if (localId != null) {
                    // A listed scene leaves the market first; if it can't, the scene stays and the line says why
                    checking = true
                    scope.launch {
                        try {
                            deleteProblem = model.deleteScene(localId) {
                                onDelete(localId)
                                leave()
                            }
                        } finally {
                            checking = false
                        }
                    }
                }
            }
        },
        onBack = { leave() },
        credit = credit,
        market = { if (localId != null) SceneMarketSection(localId) },
        deleteProblem = deleteProblem,
        chip = chip,
        asking = asking && chip == MarketChip.ONLY_HERE,
        onAnswered = { asking = false },
        onPut = { marketModel?.requestPut() },
        onSeeListing = { marketModel?.listingToOpen()?.let(onOpenListing) },
        tip = tip && chip == MarketChip.ONLY_HERE && !sharing,
        onTipDone = { tip = false },
        onShareMenu = if (localId != null) {
            {
                tip = false
                sharing = true
            }
        } else null,
    )
    if (sharing && localId != null) {
        SceneShareSheet(
            name = card.name,
            market = chip == MarketChip.ONLY_HERE,
            onMarket = {
                sharing = false
                marketModel?.requestPut()
            },
            onSendFile = {
                sharing = false
                onShare(localId)
            },
            onSave = {
                sharing = false
                onSave(localId)
            },
            onDismiss = { sharing = false },
        )
    }
    if (reporting && localId != null) {
        ReportSheet(
            localId = localId,
            onDelete = {
                reporting = false
                askToDelete()
            },
            onDismiss = { reporting = false },
        )
    }
}

// The screen without its model, so the previews can show it
@Composable
internal fun SceneDetailContent(
    name: String,
    // How the scene is at the limit, for what a screen reader says there
    ending: Ending = Ending.DIES,
    kind: String,
    count: Int,
    limit: Int,
    reel: Boolean,
    // Where its stages start, as fractions of the limit
    stages: List<Float>,
    inUse: Boolean,
    installed: Boolean,
    canFix: Boolean,
    canReport: Boolean,
    range: FrameRange?,
    framesShown: Int?,
    framesLoaded: Boolean,
    livingAlwaysOn: Boolean,
    // The delete confirm, while it is open
    confirm: DeleteCopy?,
    prepare: suspend (Int) -> PreparedScene?,
    onUse: () -> Unit,
    onCount: (Int) -> Unit,
    onReel: (Boolean) -> Unit,
    onThrow: () -> Unit,
    onScroll: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onFix: () -> Unit,
    onFramesShown: (Int?) -> Unit,
    onLivingAlwaysOn: (Boolean) -> Unit,
    onReport: () -> Unit,
    onDeleteClick: () -> Unit,
    onKeep: () -> Unit,
    onGo: () -> Unit,
    onBack: () -> Unit,
    // "Idea from {name} by @handle", for a scene made from a market listing
    credit: String? = null,
    // The scene's market part (put in the market, its status, take it out); nothing by default
    market: @Composable () -> Unit = {},
    // Why the last delete didn't go (its listing couldn't be taken out of the market)
    deleteProblem: String? = null,
    // Where the scene stands with the market (the chip under the name); null shows none
    chip: MarketChip? = null,
    // The pet asks to go in the market; onAnswered: either answer, so it isn't asked again this visit
    asking: Boolean = false,
    onAnswered: () -> Unit = {},
    // Put in the market (the chip, the pet's Put me in), and the live listing's page (the chip's See it)
    onPut: () -> Unit = {},
    onSeeListing: () -> Unit = {},
    // The one-time tip on the Share button
    tip: Boolean = false,
    onTipDone: () -> Unit = {},
    // The top bar's Share, or null for none (a scene that isn't installed has nothing to share)
    onShareMenu: (() -> Unit)? = null,
) {
    val c = RcTheme.colors
    val motionOn = rememberMotionOn()
    val scope = rememberCoroutineScope()
    // The question waits for the page to settle, then the pet hops and the bubble grows out of it
    var bubble by remember { mutableStateOf(false) }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(asking) {
        if (!asking) {
            bubble = false
            return@LaunchedEffect
        }
        delay(ASK_DELAY_MS)
        bubble = true
        if (motionOn) {
            hop.animateTo(ASK_HOP_DP, tween(180, easing = FastOutSlowInEasing))
            hop.animateTo(0f, RcMotion.bouncy())
        }
    }
    // Not now: the bubble shrinks into the chip, which pops, so it shows where the question went
    val fly = remember { Animatable(0f) }
    var flyBy by remember { mutableStateOf(Offset.Zero) }
    var bubbleAt by remember { mutableStateOf<Offset?>(null) }
    var chipAt by remember { mutableStateOf<Offset?>(null) }
    var chipPop by remember { mutableIntStateOf(0) }
    val notNow: () -> Unit = {
        scope.launch {
            val from = bubbleAt
            val to = chipAt
            if (motionOn && from != null && to != null) {
                flyBy = to - from
                fly.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            }
            // The bubble fades out where it landed: fly stays at the chip (the question isn't asked again this visit)
            bubble = false
            onAnswered()
            chipPop++
        }
    }
    val marketCard = remember { BringIntoViewRequester() }
    val onChip: () -> Unit = {
        when (chip) {
            MarketChip.ONLY_HERE -> onPut()
            MarketChip.LIVE -> onSeeListing()
            // Checking, waiting, not accepted, taken out: the market card says the rest
            else -> scope.launch { marketCard.bringIntoView() }
        }
    }
    Box(Modifier.fillMaxSize().background(c.background).safeDrawingPadding()) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.minimumInteractiveComponentSize())
            Row {
                if (onShareMenu != null) RcIconButton(Icons.Rounded.Share, stringResource(R.string.scene_detail_share), onShareMenu, Modifier.minimumInteractiveComponentSize())
                if (canReport) RcIconButton(Icons.Outlined.Flag, stringResource(R.string.ready_report_scene), onReport, Modifier.minimumInteractiveComponentSize())
            }
        }
        val animate = rememberAnimationsOn()
        val dead = count >= limit.coerceAtLeast(1)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .rcContentWidth(),
        ) {
            ReelStage(
                reel = reel,
                animate = animate,
                onReel = onReel,
                onThrow = onThrow,
                onScroll = onScroll,
                extra = {
                    PetAskBubble(
                        visible = bubble && !reel,
                        onNo = notNow,
                        onYes = {
                            bubble = false
                            onAnswered()
                            onPut()
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = ASK_TOP_DP.dp, end = 16.dp)
                            .onGloballyPositioned { bubbleAt = it.boundsInRoot().center }
                            .graphicsLayer {
                                val p = fly.value
                                translationX = flyBy.x * p
                                translationY = flyBy.y * p
                                scaleX = 1f - 0.8f * p
                                scaleY = 1f - 0.8f * p
                                alpha = 1f - 0.85f * p
                            },
                    )
                },
            ) {
                Stage(
                    prepare = prepare,
                    count = count,
                    limit = limit,
                    dead = dead,
                    description = stageDescription(Today(count, limit, name, false, ending)),
                    petY = STAGE_VICTIM_Y_DP.dp,
                    petSize = VICTIM_DP.dp,
                    modifier = Modifier.fillMaxWidth().height(STAGE_PAGE_DP.dp),
                    edge = c.background,
                    // The spotlight steps aside for the reel
                    light = !reel,
                    everyRiseHits = true,
                    hop = { hop.value },
                )
            }
            Column(Modifier.padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, top = 12.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (credit != null) Text(credit, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
                Text(kind, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
                if (chip != null) {
                    MarketChipPill(
                        chip,
                        pop = chipPop,
                        onClick = onChip,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .onGloballyPositioned { chipAt = it.boundsInRoot().center },
                    )
                }
            }
            ItsDay(stages, { stageIndex(stages, it, limit) }, count, limit, animate, onCount, Modifier.padding(top = 14.dp))
            Column(Modifier.padding(horizontal = RcDimens.ScreenPadding)) {
                if (range != null && range.fewest < range.frames && framesLoaded) {
                    Spacer(Modifier.height(4.dp))
                    FramesShownCard(range, framesShown, onFramesShown)
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(4.dp))
                val haptics = LocalHapticFeedback.current
                RcCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = livingAlwaysOn, role = Role.Switch, onValueChange = { on ->
                                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                onLivingAlwaysOn(on)
                            }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.scene_detail_keep_scenes_moving), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                stringResource(R.string.scene_detail_not_only_after_a_reel),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        RcSwitch(livingAlwaysOn, null)
                    }
                }
                if (installed) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionTile(stringResource(R.string.scene_detail_share), Icons.Rounded.Share, onShare, Modifier.weight(1f))
                        if (canFix) ActionTile(stringResource(R.string.redo_fix_frames), Icons.Rounded.Build, onFix, Modifier.weight(1f))
                    }
                    // Scenes are kept only on this phone: say so, with the way to keep a copy
                    Spacer(Modifier.height(10.dp))
                    ActionTile(stringResource(R.string.scene_save_to_phone), Icons.Rounded.Download, onSave, Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.scene_only_on_phone),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                    )
                }
                Box(Modifier.bringIntoViewRequester(marketCard)) { market() }
                if (installed) {
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RcTextAction(stringResource(R.string.scene_detail_delete_scene), onDeleteClick, color = c.danger, icon = Icons.Rounded.Delete)
                    }
                    // Under the delete it failed on; Try again asks again, as the first delete did
                    ProblemLine(
                        deleteProblem,
                        Modifier.padding(horizontal = 4.dp),
                        action = stringResource(R.string.problem_try_again),
                        onAction = onDeleteClick,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        NightFooter {
            if (inUse) {
                RcSecondaryButton(stringResource(R.string.market_in_use), {}, Modifier.fillMaxWidth(), enabled = false, icon = Icons.Rounded.Check)
            } else {
                RcAccentButton(stringResource(R.string.ready_use_this_scene), onUse, Modifier.fillMaxWidth())
            }
        }
    }
    // Under the Share button: the flag, when shown, sits to its right
    MarketTip(
        visible = tip && onShareMenu != null,
        arrowEnd = if (canReport) 64.dp else 16.dp,
        onOk = onTipDone,
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 62.dp, end = RcDimens.ScreenPadding),
    )
    }
    if (confirm != null) {
        RcConfirmDialog(confirm.title, confirm.text, keepText = stringResource(R.string.builder_keep_it), goText = stringResource(R.string.builder_delete), onKeep = onKeep, onGo = onGo)
    }
}

// The pet's market question: how long the page settles first, how high the pet hops, and where the bubble sits (below
// the Big | On a reel switch, by the pet's head)
private const val ASK_DELAY_MS = 700L
private const val ASK_HOP_DP = 12f
private const val ASK_TOP_DP = 50

// An icon over a label on a card, one of equal tiles in a row
@Composable
private fun ActionTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Column(
        modifier = modifier
            .rcPressScale(press)
            .height(76.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.card)
            .rcButton(label, press = press, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, maxLines = 1)
    }
}

// How many of a frame scene's frames show, from all down to the fewest that keep every clip. Saved when the
// slider is let go; all of them is saved as none, so the scene plays as made.
@Composable
private fun FramesShownCard(range: FrameRange, framesShown: Int?, onFramesShown: (Int?) -> Unit) {
    val c = RcTheme.colors
    var value by remember(range, framesShown) {
        mutableFloatStateOf((framesShown ?: range.frames).coerceIn(range.fewest, range.frames).toFloat())
    }
    val shown = value.roundToInt()
    RcCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.scene_detail_frames_shown), style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.scene_detail_of, shown, range.frames),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = c.textPrimary,
            )
        }
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = range.fewest.toFloat()..range.frames.toFloat(),
            steps = (range.frames - range.fewest - 1).coerceAtLeast(0),
            onValueChangeFinished = { onFramesShown(if (shown >= range.frames) null else shown) },
            colors = SliderDefaults.colors(
                thumbColor = c.slider,
                activeTrackColor = c.slider,
                inactiveTrackColor = c.switchTrackOff,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.semantics { stateDescription = str(R.string.scene_detail_of_frames, shown, range.frames) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.scene_detail_fewest), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Text(stringResource(R.string.scene_detail_all, range.frames), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
        }
    }
}

// How long the delete confirm waits to learn whether a remake is still running
private const val REMAKE_CHECK_MS = 3_000L

@Composable
private fun DetailPreview(dark: Boolean, inUse: Boolean, facts: SceneFacts?, confirmOpen: Boolean, dead: Boolean = false) {
    DoomPetTheme(darkTheme = dark) {
        val card = SceneCard(SceneRef.Installed("a"), stringResource(R.string.scene_detail_pebble_the_cat_with_a), stringResource(R.string.scene_detail_cartoon_30_frames), SceneGroup.YOURS, inUse)
        SceneDetailContent(
            name = card.name,
            kind = detailKind(card, facts),
            count = if (dead) 30 else 12,
            limit = 30,
            reel = false,
            stages = listOf(0f, 0.5f, 1f),
            inUse = inUse,
            installed = true,
            canFix = facts?.canFix == true,
            canReport = facts?.ourAi == true,
            range = FrameRange(frames = 30, fewest = 6),
            framesShown = 18,
            framesLoaded = true,
            livingAlwaysOn = false,
            confirm = if (confirmOpen) deleteCopy(card.name, facts) else null,
            prepare = { null },
            onUse = {}, onCount = {}, onReel = {}, onThrow = {}, onScroll = {}, onShare = {}, onSave = {}, onFix = {}, onFramesShown = {}, onLivingAlwaysOn = {},
            onReport = {}, onDeleteClick = {}, onKeep = {}, onGo = {}, onBack = {},
        )
    }
}

private val OUR_AI = SceneFacts("a", ourAi = true, style = KitStyle.CARTOON, paid = 3, canFix = true, remakeRunning = false)
private val IMPORTED = SceneFacts("a", ourAi = false, style = null, paid = null, canFix = false, remakeRunning = false)

@Preview(name = "Our AI, light", widthDp = 360, heightDp = 780)
@Composable
private fun OurAiLight() = DetailPreview(dark = false, inUse = false, facts = OUR_AI, confirmOpen = false)

@Preview(name = "Our AI, dark, in use", widthDp = 360, heightDp = 780)
@Composable
private fun OurAiDarkInUse() = DetailPreview(dark = true, inUse = true, facts = OUR_AI, confirmOpen = false)

@Preview(name = "Imported, light, in use", widthDp = 360, heightDp = 780)
@Composable
private fun ImportedLight() = DetailPreview(dark = false, inUse = true, facts = IMPORTED, confirmOpen = false)

@Preview(name = "Imported, dark", widthDp = 360, heightDp = 780)
@Composable
private fun ImportedDark() = DetailPreview(dark = true, inUse = false, facts = IMPORTED, confirmOpen = false, dead = true)

@Preview(name = "Delete confirm, light", widthDp = 360, heightDp = 780)
@Composable
private fun ConfirmLight() = DetailPreview(dark = false, inUse = false, facts = OUR_AI.copy(remakeRunning = true), confirmOpen = true)

@Preview(name = "Delete confirm, dark", widthDp = 360, heightDp = 780)
@Composable
private fun ConfirmDark() = DetailPreview(dark = true, inUse = false, facts = IMPORTED, confirmOpen = true)
