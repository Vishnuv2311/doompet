package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.builder.ScenePreviewDialog
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.market.SceneMarketSection
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// One of the user's scenes: the live pet at today's count, then what can be done with it. Built-in scenes have
// no detail, and a scene that is gone (deleted from elsewhere, or restored after the process died) pops back.
@Composable
fun SceneDetailScreen(
    ref: SceneRef,
    count: Int,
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
    onFix: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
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
        is SceneRef.BuiltIn -> true
        is SceneRef.Installed -> packsLoaded && packs.none { it.localId == ref.localId }
        is SceneRef.Lab -> labLoaded && labScenes.none { it.id == ref.id }
    }
    LaunchedEffect(gone) { if (gone) leave() }

    val facts by model.facts.collectAsState()
    val fact = localId?.let { facts[it] }
    val card = remember(ref, packs, packFrames, labScenes, facts) {
        sceneCards(ref, packs, packFrames, labScenes, facts).firstOrNull { it.ref == ref && it.hasOptions }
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

    val range = when (ref) {
        is SceneRef.Lab -> labScenes.firstOrNull { it.id == ref.id }?.range
        is SceneRef.Installed -> packFrames[ref.localId]
        is SceneRef.BuiltIn -> null
    }
    // Read once; the slider then holds the value it is moved to
    var framesShown by remember(ref) { mutableStateOf<Int?>(null) }
    var framesLoaded by remember(ref) { mutableStateOf(false) }
    LaunchedEffect(ref) {
        framesShown = model.framesShown(ref)
        framesLoaded = true
    }

    var previewing by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    // Whether the confirm is open, and whether it names a remake (the copy itself is made from the facts as they are)
    var confirming by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var namesRemake by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    // Whether the confirm says the scene is in the market; the market's line when taking it out failed
    var listed by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    var deleteProblem by remember(ref) { mutableStateOf<String?>(null) }
    var checking by remember(ref) { mutableStateOf(false) }
    var reporting by rememberSaveable(ref.encode()) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val stage = remember<suspend (Int) -> PreparedScene?>(ref, preview) { { px -> preview(ref, px) } }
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

    SceneDetailContent(
        name = card.name,
        kind = detailKind(card, fact),
        count = count,
        limit = limit,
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
        onPreview = { previewing = true },
        onShare = { localId?.let(onShare) },
        onFix = { localId?.let(onFix) },
        onFramesShown = { frames ->
            framesShown = frames
            model.setFramesShown(ref, frames)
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
    )
    if (previewing) ScenePreviewDialog(prepare = { px -> preview(ref, px) }, onDismiss = { previewing = false })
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
    kind: String,
    count: Int,
    limit: Int,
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
    onPreview: () -> Unit,
    onShare: () -> Unit,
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
) {
    val c = RcTheme.colors
    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, Modifier.minimumInteractiveComponentSize())
            if (canReport) RcIconButton(Icons.Outlined.Flag, "Report scene", onReport, Modifier.minimumInteractiveComponentSize())
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .rcContentWidth()
                .padding(horizontal = RcDimens.ScreenPadding),
        ) {
            val dead = count >= limit.coerceAtLeast(1)
            val shape = RoundedCornerShape(30.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(STAGE_DP.dp)
                    .clip(shape)
                    .background(c.tile)
                    .border(BorderStroke(1.dp, c.tileLine), shape),
            ) {
                Stage(
                    prepare = prepare,
                    count = count,
                    limit = limit,
                    dead = dead,
                    description = if (dead) "$name, dead" else "$name, $count of $limit reels",
                    // The pet stands 4 dp above the floor of the stage
                    petY = (STAGE_DP - PET_FLOOR_DP - PET_DP / 2f).dp,
                    petSize = PET_DP.dp,
                    modifier = Modifier.matchParentSize(),
                    edge = c.tile,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (credit != null) Text(credit, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            Text(kind, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(16.dp))
            if (inUse) {
                RcSecondaryButton("In use", {}, Modifier.fillMaxWidth(), enabled = false, icon = Icons.Rounded.Check)
            } else {
                RcAccentButton("Use this scene", onUse, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile("Preview", Icons.Rounded.Visibility, onPreview, Modifier.weight(1f))
                if (installed) ActionTile("Share", Icons.Rounded.Share, onShare, Modifier.weight(1f))
                if (canFix) ActionTile("Fix frames", Icons.Rounded.Build, onFix, Modifier.weight(1f))
            }
            market()
            if (range != null && range.fewest < range.frames && framesLoaded) {
                Spacer(Modifier.height(12.dp))
                FramesShownCard(range, framesShown, onFramesShown)
            }
            Spacer(Modifier.height(12.dp))
            RcCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = livingAlwaysOn, role = Role.Switch, onValueChange = onLivingAlwaysOn),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Keep scenes moving", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(
                            "Uses more battery",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    RcSwitch(livingAlwaysOn, null)
                }
            }
            if (installed) {
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    RcTextAction("Delete scene", onDeleteClick, color = c.danger, icon = Icons.Rounded.Delete)
                }
                if (deleteProblem != null) {
                    Text(
                        deleteProblem,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirm != null) {
        RcConfirmDialog(confirm.title, confirm.text, keepText = "Keep it", goText = "Delete", onKeep = onKeep, onGo = onGo)
    }
}

// An icon over a label on a card, one of equal tiles in a row
@Composable
private fun ActionTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Column(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.card)
            .rcButton(label, onClick = onClick),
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
            Text("Frames shown", style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text(
                "$shown of ${range.frames}",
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
                thumbColor = c.ink,
                activeTrackColor = c.ink,
                inactiveTrackColor = c.switchTrackOff,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.semantics { stateDescription = "$shown of ${range.frames} frames" },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Fewest", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Text("All ${range.frames}", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.BatteryFull, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
            Text(
                "Fewer frames use less battery",
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
            )
        }
    }
}

// The stage is 252 dp tall with a 236 dp pet standing 4 dp above its floor
private const val STAGE_DP = 252
private const val PET_DP = 236
private const val PET_FLOOR_DP = 4
// How long the delete confirm waits to learn whether a remake is still running
private const val REMAKE_CHECK_MS = 3_000L

@Composable
private fun DetailPreview(dark: Boolean, inUse: Boolean, facts: SceneFacts?, confirmOpen: Boolean, dead: Boolean = false) {
    DoomPetTheme(darkTheme = dark) {
        val card = SceneCard(SceneRef.Installed("a"), "Pebble the cat with a very long name that wraps", "Cartoon · 30 frames", SceneGroup.YOURS, inUse, true)
        SceneDetailContent(
            name = card.name,
            kind = detailKind(card, facts),
            count = if (dead) 30 else 12,
            limit = 30,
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
            onUse = {}, onPreview = {}, onShare = {}, onFix = {}, onFramesShown = {}, onLivingAlwaysOn = {},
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
