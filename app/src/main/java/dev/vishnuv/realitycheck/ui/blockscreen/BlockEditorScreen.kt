package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.blockscreen.fitCanvas
import dev.vishnuv.realitycheck.limits.OPEN_WAIT_S
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.ProblemMark
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.findActivity
import dev.vishnuv.realitycheck.ui.limits.BlockLayout
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.Manrope
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

/** The one curve for the editor's motion (Global Constraints), unless the system owns the motion. */
internal val EditorEase = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

// The chrome sits on the user's own design, so it is the same in both themes
private val ChromeFill = Color.Black.copy(alpha = 0.35f)
private val BinRed = Color(0xFFE5484D)
private val Ink = Color(0xFF1C1C1E)
private const val DIM = 0.45f
private val SWITCH_TEXT: String get() = str(R.string.block_editor_use_for_all_limited_apps)
private const val FADE_MS = 150

private val BIN = 64.dp
// The bin's centre sits level with the check's
private val BIN_CENTRE_UP = BlockLayout.EditorCheckBottom + BlockLayout.EditorCheckSize / 2
private val BIN_REACH = 56.dp
private val LAYER_GRACE = 10.dp

/** What the editor's controls do. The defaults do nothing, for previews. */
internal class EditorActions(
    val close: () -> Unit = {},
    val undo: () -> Unit = {},
    val photo: () -> Unit = {},
    val background: () -> Unit = {},
    val addText: (cx: Float, cy: Float) -> Unit = { _, _ -> },
    val select: (String?) -> Unit = {},
    val edit: (String) -> Unit = {},
    val transform: (TextLayer) -> Unit = {},
    val endGesture: () -> Unit = {},
    val delete: (String) -> Unit = {},
    val commit: (id: String, text: String, font: DesignFont, argb: Int, pill: Pill, align: Align) -> Unit = { _, _, _, _, _, _ -> },
    val shared: (Boolean) -> Unit = {},
    val save: () -> Unit = {},
)

/**
 * The block screen editor for one limited app, full screen in the WhatsApp status model. [onFinish] runs when
 * it closes, saved or not (the caller goes back to the app's limit sheet), told whether a limit was saved.
 */
@Composable
fun BlockEditorScreen(
    packageName: String,
    limitToSave: Int?,
    shared: Boolean,
    onFinish: (savedLimit: Boolean) -> Unit,
    model: BlockEditorViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val pill = LocalProblemPill.current
    var sheet by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) model.setPhoto(uri) }
    val pickPhoto = { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    val finished by rememberUpdatedState(onFinish)
    val save = { model.save { savedLimit -> finished(savedLimit) } }

    fun leave() {
        finished(false)
        model.finish()
    }

    fun close() {
        if (state.saving) return
        if (model.dirty) asking = true else leave()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A new design takes the window's portrait shape, whichever way the phone is held
        val aspect = (minOf(maxWidth, maxHeight) / maxOf(maxWidth, maxHeight)).takeIf { it > 0f } ?: 0.45f
        LaunchedEffect(packageName) { if (!model.open(packageName, limitToSave, shared, aspect)) finished(false) }

        val actions = remember(model) {
            EditorActions(
                close = ::close,
                undo = model::undo,
                photo = pickPhoto,
                background = {
                    model.select(null)
                    sheet = true
                },
                addText = model::addText,
                select = model::select,
                edit = model::edit,
                transform = { l -> model.transform(l.id, l.cx, l.cy, l.scale, l.rotation) },
                endGesture = model::endGesture,
                delete = model::delete,
                commit = model::commitText,
                shared = model::setShared,
                save = save,
            )
        }
        BlockEditorContent(state, actions)
    }

    // The model outlives the screen (it is the activity's), so a screen that leaves the stack any way at all
    // (even replaced from outside) drops its draft; a rotation or a process death, which pass through
    // DESTROYED, keep it
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(model, lifecycle) {
        onDispose { if (lifecycle.currentState != Lifecycle.State.DESTROYED) model.finish() }
    }

    // The text tool takes Back first (its own handler); then this asks before throwing changes away
    BackHandler(enabled = state.editing == null) { close() }

    val design = state.design
    if (sheet && design != null) {
        BackgroundSheet(
            background = design.background,
            photo = state.photo,
            onColour = model::setColour,
            // The sheet closes first: it is its own window, and a photo that won't open says so in the pill below it
            onPhoto = {
                sheet = false
                pickPhoto()
            },
            onDismiss = { sheet = false },
        )
    }
    if (asking) {
        RcConfirmDialog(
            title = stringResource(R.string.block_editor_discard_changes),
            text = stringResource(R.string.block_editor_your_changes_to_the_block, state.app),
            keepText = stringResource(R.string.block_editor_keep_editing),
            goText = stringResource(R.string.block_editor_discard),
            onKeep = { asking = false },
            onGo = {
                asking = false
                leave()
            },
        )
    }
    // A save or a photo that failed says so in the pill, with the way on. The pill can outlive this screen (and the
    // model is the activity's, so it may hold another app's draft by then): its buttons do nothing once it's gone.
    val onScreen = remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { onScreen.value = false } }
    LaunchedEffect(state.failure) {
        when (state.failure ?: return@LaunchedEffect) {
            EditorFailure.SAVE -> pill.show(str(R.string.block_editor_couldn_t_save_the_design), str(R.string.problem_try_again)) {
                if (onScreen.value) save()
            }
            EditorFailure.PHOTO -> pill.show(str(R.string.block_editor_photo_won_t_open), str(R.string.block_editor_pick_photo)) {
                if (onScreen.value) pickPhoto()
            }
        }
        model.failureShown()
    }
}

/** Light status bar icons over a light design; white ones over a dark design and in the text tool. */
private fun lightDesign(design: BlockDesign): Boolean = when (val bg = design.background) {
    is Background.Colour -> Color(bg.argb).luminance() > 0.6f
    is Background.Photo -> false
}

/** [onRecompose] runs after each recomposition of the editor's body; the recomposition test counts them. */
@Composable
internal fun BlockEditorContent(state: EditorState, actions: EditorActions, onRecompose: (() -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        if (state.loadFailed) {
            LoadFailed(actions.close)
            return@BoxWithConstraints
        }
        val design = state.design ?: return@BoxWithConstraints
        val density = LocalDensity.current
        val haptics = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val animate = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
        val drag = remember { LayerDrag() }
        val editing = state.editing
        val moving = drag.movingId != null
        val chrome = editing == null && !moving && !state.saving

        SystemBarIcons(light = editing == null && lightDesign(design))

        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val box = fitCanvas(w, h, design.aspect)
        val geometry = with(density) {
            CanvasGeometry(
                box = box,
                binCentre = Offset(w / 2f, h - navBottom - BIN_CENTRE_UP.toPx()),
                binRadius = BIN_REACH.toPx(),
                ghostTop = h - navBottom - (BlockLayout.CloseBottom + BlockLayout.CloseHeight).toPx(),
                ghostBottom = h - navBottom - BlockLayout.OpenBottom.toPx(),
                hitSlop = LAYER_GRACE.toPx(),
            )
        }
        // The gesture lives across recompositions; it reads these at the moment it needs them
        val geo by rememberUpdatedState(geometry.takeIf { editing == null && !state.saving })
        val layers by rememberUpdatedState(design.layers)
        val selected by rememberUpdatedState(state.selectedId)
        val act by rememberUpdatedState(actions)
        val a11y = remember { LayerA11y(act = { act }, selectedId = { selected }, live = { geo != null }) }

        LaunchedEffect(drag.movingId) {
            if (drag.movingId != null) drag.lift.animateTo(1.04f, tween(100, easing = EditorEase)) else drag.lift.snapTo(1f)
        }
        LaunchedEffect(drag.overBin) { drag.doom.animateTo(if (drag.overBin) 1f else 0f, tween(FADE_MS, easing = EditorEase)) }

        DesignCanvas(
            design = design,
            photo = state.photo,
            modifier = Modifier.fillMaxSize().layerGestures(
                drag = drag,
                geometry = { geo },
                layers = { layers },
                selected = { selected },
                onTap = { hit, at ->
                    val b = geo?.box ?: return@layerGestures
                    when {
                        hit != null && hit == selected -> act.edit(hit)
                        hit != null -> act.select(hit)
                        selected != null -> act.select(null)
                        else -> act.addText((at.x - b.left) / b.width, (at.y - b.top) / b.height)
                    }
                },
                onStart = { id -> act.select(id) },
                // The design takes the move once, at the end: one recomposition per gesture, not per event
                onEnd = { layer ->
                    act.transform(layer)
                    act.endGesture()
                },
                onDrop = { layer ->
                    val g = geo
                    if (g == null || !animate) {
                        act.delete(layer.id)
                    } else {
                        drag.dropping(layer.id, g.binCentre)
                        scope.launch {
                            try {
                                drag.drop.snapTo(0f)
                                drag.drop.animateTo(1f, tween(180, easing = EditorEase))
                            } finally {
                                // Also if the screen leaves mid-fall: the text is in the bin either way
                                act.delete(layer.id)
                                drag.dropped()
                            }
                        }
                    }
                },
                onSnap = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) },
                onBin = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
            ),
            selectedId = state.selectedId.takeIf { editing == null && !state.saving },
            hiddenId = state.editingId,
            layerModifier = { drag.layerModifier(it).then(a11y.modifier(it.id, it.id == state.selectedId)) },
            describe = { "Text: ${it.text}" },
        )
        SideEffect {
            drag.forget(design.layers)
            a11y.forget(design.layers)
            onRecompose?.invoke()
        }

        // The block screen's own bottom, so what is designed is what shows: its scrim, then ghosts of its buttons
        Scrim()
        AnimatedVisibility(editing == null && !state.saving, Modifier.fillMaxSize(), enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS))) {
            Ghosts(state.app, lit = drag.overGhost, dragging = moving)
        }
        Guides(box, drag.snapX, drag.snapY)
        AnimatedVisibility(design.layers.isEmpty() && chrome, Modifier.fillMaxSize(), enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS))) {
            Hint(design)
        }
        Dim(editing != null)

        AnimatedVisibility(chrome, Modifier.fillMaxWidth(), enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS))) {
            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                TopBar(state.canUndo, actions)
                Spacer(Modifier.height(6.dp))
                SwitchChip(state.shared, actions.shared, Modifier.align(Alignment.CenterHorizontally))
            }
        }
        AnimatedVisibility(
            chrome,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = BlockLayout.EditorCheckEnd, bottom = BlockLayout.EditorCheckBottom),
            enter = fadeIn(tween(FADE_MS)),
            exit = fadeOut(tween(FADE_MS)),
        ) {
            Check(actions.save)
        }
        Bin(shown = moving, over = drag.overBin, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = BIN_CENTRE_UP - BIN / 2))

        if (editing != null) {
            TextTool(editing, onDone = { text, font, argb, pill, align -> act.commit(editing.id, text, font, argb, pill, align) })
        }
    }
}

/**
 * What a screen reader can do with each text, as it can't drag: the text is a button that selects it, or edits it
 * once selected, as a tap does, with Edit and Delete as actions (Delete goes through undo, as the bin does). Nothing
 * works while the text tool is open or the design is saving ([live]). One modifier per text and selection, so a
 * recomposition hands DesignCanvas the same one.
 */
private class LayerA11y(
    private val act: () -> EditorActions,
    private val selectedId: () -> String?,
    private val live: () -> Boolean,
) {
    private val made = HashMap<String, Pair<Boolean, Modifier>>()

    // A cached instance per text, not a modifier factory, as LayerDrag.layerModifier
    @Suppress("ModifierFactoryExtensionFunction")
    fun modifier(id: String, isSelected: Boolean): Modifier {
        made[id]?.let { (was, modifier) -> if (was == isSelected) return modifier }
        val modifier = Modifier.semantics {
            role = Role.Button
            // Said, not "checked": a button's selected state reads as checked
            if (isSelected) stateDescription = "Selected"
            onClick(label = if (isSelected) "Edit" else "Select") {
                if (!live()) return@onClick false
                if (selectedId() == id) act().edit(id) else act().select(id)
                true
            }
            customActions = listOf(
                CustomAccessibilityAction("Edit") { live().also { if (it) act().edit(id) } },
                CustomAccessibilityAction("Delete") { live().also { if (it) act().delete(id) } },
            )
        }
        made[id] = isSelected to modifier
        return modifier
    }

    fun forget(layers: List<TextLayer>) {
        if (made.size > layers.size) made.keys.retainAll(layers.mapTo(HashSet()) { it.id })
    }
}

// The saved design couldn't be read: only Close works, and the check can't save over it
@Composable
private fun BoxScope.LoadFailed(onClose: () -> Unit) {
    SystemBarIcons(light = false)
    Column(
        Modifier.align(Alignment.Center).padding(horizontal = 32.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProblemMark(size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.block_editor_design_damaged),
            style = chromeText(20, FontWeight.SemiBold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.block_editor_start_a_new_one),
            style = chromeText(15, FontWeight.Medium),
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        EditorPillButton(stringResource(R.string.block_editor_close), onClose)
    }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp)) {
        EditorButton(stringResource(R.string.block_editor_close), onClose) { ChromeIcon(Icons.Rounded.Close) }
    }
    Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = BlockLayout.EditorCheckEnd, bottom = BlockLayout.EditorCheckBottom)) {
        Check(enabled = false, onClick = {})
    }
}

// Over the design, the status and navigation bar icons follow its brightness; they go back on leaving
@Composable
private fun SystemBarIcons(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(light) {
        val window = view.context.findActivity()?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val nav = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = nav
        }
    }
}

@Composable
private fun Scrim() {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val top = size.height * (1f - BlockLayout.ScrimFraction)
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = BlockLayout.ScrimAlpha)), startY = top, endY = size.height),
                topLeft = Offset(0f, top),
            )
        },
    )
}

// Dashed ghosts of Close and Open where the block screen puts them; they light up while a text overlaps them
@Composable
private fun Ghosts(app: String, lit: Boolean, dragging: Boolean) {
    val closeLine by animateFloatAsState(if (lit) 0.95f else 0.5f, tween(FADE_MS), label = "closeLine")
    val closeText by animateFloatAsState(if (lit) 0.95f else 0.58f, tween(FADE_MS), label = "closeText")
    val openLine by animateFloatAsState(if (lit) 0.95f else 0.38f, tween(FADE_MS), label = "openLine")
    val openText by animateFloatAsState(if (lit) 0.95f else 0.45f, tween(FADE_MS), label = "openText")
    val change by animateFloatAsState(if (dragging) 0f else 0.45f, tween(FADE_MS), label = "change")
    Box(Modifier.fillMaxSize().navigationBarsPadding().clearAndSetSemantics {}) {
        GhostPill(stringResource(R.string.block_editor_close_2, app), BlockLayout.CloseBottom, BlockLayout.CloseHeight, { closeLine }, { closeText }, FontWeight.Bold)
        GhostPill(stringResource(R.string.block_editor_open_in_s, OPEN_WAIT_S), BlockLayout.OpenBottom, BlockLayout.OpenHeight, { openLine }, { openText }, FontWeight.SemiBold)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BlockLayout.ChangeLimitBottom)
                .fillMaxWidth()
                .height(BlockLayout.ChangeLimitHeight)
                .graphicsLayer { alpha = change },
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.block_editor_change_the_limit), style = chromeText(15, FontWeight.SemiBold), color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun BoxScope.GhostPill(text: String, bottom: Dp, height: Dp, line: () -> Float, ink: () -> Float, weight: FontWeight) {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottom)
            // As wide as the block screen's own buttons, which stop at the content width on a wide screen
            .widthIn(max = RcDimens.MaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = BlockLayout.ButtonSideInset)
            .height(height)
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = line()),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = size.copy(width = size.width - stroke, height = size.height - stroke),
                    cornerRadius = CornerRadius(size.height / 2),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = chromeText(15, weight),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp).graphicsLayer { alpha = ink() },
        )
    }
}

// 1 dp accent lines through the middle of the design, on the moment a centre catches, gone in 100 ms
@Composable
private fun Guides(box: dev.vishnuv.realitycheck.blockscreen.Box, vertical: Boolean, horizontal: Boolean) {
    val accent = RcTheme.colors.accent
    val v by animateFloatAsState(if (vertical) 0.9f else 0f, if (vertical) snap() else tween(100), label = "v")
    val hz by animateFloatAsState(if (horizontal) 0.9f else 0f, if (horizontal) snap() else tween(100), label = "h")
    Canvas(Modifier.fillMaxSize()) {
        val line = 1.dp.toPx()
        if (v > 0f) {
            val x = box.left + box.width / 2f
            drawLine(accent.copy(alpha = v), Offset(x, box.top), Offset(x, box.top + box.height), line)
        }
        if (hz > 0f) {
            val y = box.top + box.height / 2f
            drawLine(accent.copy(alpha = hz), Offset(box.left, y), Offset(box.left + box.width, y), line)
        }
    }
}

@Composable
private fun Hint(design: BlockDesign) {
    val colour = if (lightDesign(design)) Ink.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.62f)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.Center).offset(y = (-24).dp).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.block_editor_tap_to_type), style = chromeText(30, FontWeight.SemiBold).copy(lineHeight = 36.sp, letterSpacing = (-0.4).sp), color = colour, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.block_editor_or_add_a_photo_from), style = chromeText(15, FontWeight.Medium), color = colour, textAlign = TextAlign.Center)
        }
    }
}

// The canvas dims to black at 0.45 for the text tool (200 ms in, 150 ms out)
@Composable
private fun Dim(on: Boolean) {
    val alpha by animateFloatAsState(if (on) DIM else 0f, tween(if (on) 200 else FADE_MS, easing = EditorEase), label = "dim")
    Box(Modifier.fillMaxSize().drawBehind { if (alpha > 0f) drawRect(Color.Black.copy(alpha = alpha)) })
}

@Composable
private fun TopBar(canUndo: Boolean, actions: EditorActions) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorButton(stringResource(R.string.block_editor_close), actions.close) { ChromeIcon(Icons.Rounded.Close) }
        AnimatedVisibility(canUndo, enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS))) {
            EditorButton(stringResource(R.string.block_editor_undo), actions.undo) { ChromeIcon(Icons.AutoMirrored.Rounded.Undo) }
        }
        Spacer(Modifier.weight(1f))
        EditorButton(stringResource(R.string.block_editor_add_photo), actions.photo) { ChromeIcon(Icons.Outlined.Image) }
        EditorButton(stringResource(R.string.block_editor_background_colour), actions.background) { ChromeIcon(Icons.Outlined.Palette) }
        EditorButton(stringResource(R.string.block_editor_add_text), { actions.addText(0.5f, 0.5f) }) { ChromeIcon(Icons.Rounded.TextFields) }
    }
}

@Composable
private fun ChromeIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
}

/** A 40 dp round button on black at 0.35, in a 48 dp touch target, labelled for screen readers. */
@Composable
internal fun EditorButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(bounded = false, radius = 20.dp), role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).background(ChromeFill, CircleShape), contentAlignment = Alignment.Center) { content() }
    }
}

/** The text tool's Done: a pill on the same black, 40 dp tall in a 48 dp touch target. */
@Composable
internal fun EditorPillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            // Its words as the label, set here: with the text merged in, the node didn't say it is a button
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).background(ChromeFill).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text(label, style = chromeText(15, FontWeight.Bold), color = Color.White, maxLines = 1)
        }
    }
}

// The switch, centred under the top bar: changing only it is a change worth asking about
@Composable
private fun SwitchChip(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val knob by animateFloatAsState(if (on) 1f else 0f, tween(FADE_MS, easing = EditorEase), label = "knob")
    val track by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.28f), tween(FADE_MS), label = "track")
    val thumb by animateColorAsState(if (on) Ink else Color.White, tween(FADE_MS), label = "thumb")
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(max = 360.dp)
            .toggleable(value = on, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Switch, onValueChange = onChange)
            // One switch with its words, on or off; the toggle's own click stays
            .clearAndSetSemantics {
                contentDescription = SWITCH_TEXT
                role = Role.Switch
                toggleableState = ToggleableState(on)
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(ChromeFill).padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(width = 30.dp, height = 18.dp).background(track, CircleShape).drawBehind {
                    val r = 7.dp.toPx()
                    val inset = 2.dp.toPx() + r
                    drawCircle(thumb, r, Offset(inset + (size.width - inset * 2) * knob, size.height / 2))
                },
            )
            Spacer(Modifier.width(8.dp))
            Text(SWITCH_TEXT, style = chromeText(13, FontWeight.SemiBold), color = Color.White, maxLines = 2)
        }
    }
}

// The editor's one filled button
@Composable
private fun Check(onClick: () -> Unit, enabled: Boolean = true) {
    val c = RcTheme.colors
    Box(
        Modifier
            .size(BlockLayout.EditorCheckSize)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(c.accent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = "Save"
                role = Role.Button
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(28.dp))
    }
}

// Fades in at the bottom centre while a text moves; red and 1.2x while it is over the bin
@Composable
private fun Bin(shown: Boolean, over: Boolean, modifier: Modifier) {
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(FADE_MS, easing = EditorEase), label = "binAlpha")
    val scale by animateFloatAsState(if (!shown) 0.8f else if (over) 1.2f else 1f, tween(FADE_MS, easing = EditorEase), label = "binScale")
    val fill by animateColorAsState(if (over) BinRed else Color.Black.copy(alpha = 0.5f), tween(FADE_MS), label = "binFill")
    val ring by animateFloatAsState(if (over) 0f else 0.3f, tween(FADE_MS), label = "binRing")
    Box(
        modifier
            .size(BIN)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .background(fill, CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = ring), CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

private fun chromeText(size: Int, weight: FontWeight) = TextStyle(fontFamily = Manrope, fontWeight = weight, fontSize = size.sp, lineHeight = (size + 5).sp)

// ---- Previews. The chrome is the same in both themes; only the sheet and the dialog follow the theme. ----

private val sampleLayers = listOf(
    TextLayer("a", "Put it down.", 0xFFFFEA00.toInt(), DesignFont.IMPACT, Pill.NONE, Align.CENTER, 0.5f, 0.25f, 1.75f, -4f),
    TextLayer("b", "You said 45 minutes.", 0xFF00E5FF.toInt(), DesignFont.SERIF, Pill.TRANSLUCENT, Align.CENTER, 0.5f, 0.42f, 1f, 0f),
    TextLayer("c", "Past you, 9 am", 0xFFFF4081.toInt(), DesignFont.SCRIPT, Pill.NONE, Align.CENTER, 0.6f, 0.53f, 1.05f, -7f),
)
private val emptyState = EditorState(design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[3]), layers = emptyList()), app = "Instagram")
private val layersState = EditorState(
    design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[14]), layers = sampleLayers),
    selectedId = "b",
    canUndo = true,
    app = "Instagram",
)
private val textState = layersState.copy(selectedId = null, editingId = "b", editing = sampleLayers[1])

@Composable
private fun Phone(dark: Boolean, content: @Composable () -> Unit) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.width(390.dp).height(844.dp)) { content() }
    }
}

@Preview(name = "Empty, light", widthDp = 390, heightDp = 844)
@Composable
private fun EmptyLightPreview() = Phone(false) { BlockEditorContent(emptyState, EditorActions()) }

@Preview(name = "Empty, dark", widthDp = 390, heightDp = 844)
@Composable
private fun EmptyDarkPreview() = Phone(true) { BlockEditorContent(emptyState, EditorActions()) }

@Preview(name = "Three layers, one selected, light", widthDp = 390, heightDp = 844)
@Composable
private fun LayersLightPreview() = Phone(false) { BlockEditorContent(layersState, EditorActions()) }

@Preview(name = "Three layers, one selected, dark", widthDp = 390, heightDp = 844)
@Composable
private fun LayersDarkPreview() = Phone(true) { BlockEditorContent(layersState.copy(shared = true), EditorActions()) }

@Preview(name = "Text tool, light", widthDp = 390, heightDp = 844)
@Composable
private fun TextLightPreview() = Phone(false) { BlockEditorContent(textState, EditorActions()) }

@Preview(name = "Text tool, dark", widthDp = 390, heightDp = 844)
@Composable
private fun TextDarkPreview() = Phone(true) { BlockEditorContent(textState, EditorActions()) }

// The sheet over the editor: drawn in place, as a modal sheet's window doesn't render in a still preview
@Composable
private fun SheetOver(dark: Boolean) = Phone(dark) {
    BlockEditorContent(layersState.copy(selectedId = null), EditorActions())
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(RcTheme.colors.sheet).padding(top = 22.dp)) {
            BackgroundSheetContent((layersState.design!!.background), null, {}, {}, {})
        }
    }
}

@Preview(name = "Background sheet, light", widthDp = 390, heightDp = 844)
@Composable
private fun SheetLightPreview() = SheetOver(false)

@Preview(name = "Background sheet, dark", widthDp = 390, heightDp = 844)
@Composable
private fun SheetDarkPreview() = SheetOver(true)

@Composable
private fun DiscardOver(dark: Boolean) = Phone(dark) {
    BlockEditorContent(layersState.copy(selectedId = null), EditorActions())
    RcConfirmDialog(str(R.string.block_editor_discard_changes), str(R.string.block_editor_your_changes_to_the_instagram), str(R.string.block_editor_keep_editing), "Discard", {}, {})
}

@Preview(name = "Discard dialog, light", widthDp = 390, heightDp = 844)
@Composable
private fun DiscardLightPreview() = DiscardOver(false)

@Preview(name = "Discard dialog, dark", widthDp = 390, heightDp = 844)
@Composable
private fun DiscardDarkPreview() = DiscardOver(true)
