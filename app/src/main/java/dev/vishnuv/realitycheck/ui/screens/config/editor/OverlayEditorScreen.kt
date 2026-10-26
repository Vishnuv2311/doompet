package dev.vishnuv.realitycheck.ui.screens.config.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import dev.vishnuv.realitycheck.ui.components.RcDialog
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs

/**
 * Overlay creator modelled on WhatsApp's status editor so it needs no explanation:
 * - Without an image it opens on a colored background; tapping it starts typing.
 * - Top-right tools: undo/redo, gallery image, background palette, add text (Aa).
 * - Tap a text to edit it, drag/pinch/rotate to place it, drag it onto the bin to delete.
 * - The round check button saves.
 */
@Composable
fun OverlayEditorScreen(
    initialImageUri: String? = null,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    viewModel: OverlayEditorViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val editingText = viewModel.editingText
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    // Records only the canvas (background + texts), not the editor controls
    val graphicsLayer = rememberGraphicsLayer()

    var showPalette by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var draggingTextId by remember { mutableStateOf<String?>(null) }
    var isOverTrash by remember { mutableStateOf(false) }
    var trashBounds by remember { mutableStateOf(Rect.Zero) }

    val pickMedia = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.updateBackgroundImage(uri.toString())
            }
        }
    )

    LaunchedEffect(Unit) { viewModel.start(initialImageUri) }

    fun close() {
        if (viewModel.hasChanges) showDiscardDialog = true else onBack()
    }

    BackHandler {
        when {
            editingText != null -> viewModel.commitEditingText()
            showPalette -> showPalette = false
            else -> close()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // The block overlay mostly covers apps in portrait, so a landscape or unfolded window
        // edits a portrait canvas with the same shape instead of saving a wide image
        val portraitRatio = (minOf(maxWidth, maxHeight) / maxOf(maxWidth, maxHeight)).takeIf { it > 0f } ?: 1f

        // Canvas: exactly what gets saved as the overlay image
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .aspectRatio(portraitRatio, matchHeightConstraintsFirst = true)
                .drawWithContent {
                    graphicsLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(graphicsLayer)
                }
                .pointerInput(Unit) {
                    // Like a WhatsApp text status, tapping empty space starts typing
                    detectTapGestures {
                        if (showPalette) showPalette = false else viewModel.startNewText()
                    }
                }
        ) {
            if (state.backgroundImageUri != null) {
                AsyncImage(
                    model = state.backgroundImageUri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(state.backgroundColor))
            }

            state.textOverlays.forEach { textOverlay ->
                // The text being typed is shown by the edit layer instead
                if (textOverlay.id == editingText?.id) return@forEach
                key(textOverlay.id) {
                    CanvasText(
                        overlay = textOverlay,
                        isOverTrash = isOverTrash && draggingTextId == textOverlay.id,
                        modifier = Modifier.align(Alignment.Center),
                        onTap = { viewModel.editText(textOverlay.id) },
                        onDragStart = { draggingTextId = textOverlay.id },
                        onTransform = { pan, zoom, rotation, pointerInRoot ->
                            viewModel.updateTextTransform(textOverlay.id, pan, zoom, rotation)
                            val over = trashBounds.inflate(24f).contains(pointerInRoot)
                            if (over && !isOverTrash) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            isOverTrash = over
                        },
                        onDragEnd = {
                            if (isOverTrash) {
                                viewModel.deleteTextOverlay(textOverlay.id)
                            } else {
                                viewModel.finalizeTextTransform()
                            }
                            draggingTextId = null
                            isOverTrash = false
                        }
                    )
                }
            }
        }

        val chromeVisible = editingText == null && draggingTextId == null && !isSaving

        if (chromeVisible && state.backgroundImageUri == null && state.textOverlays.isEmpty()) {
            val hintColor = state.backgroundColor.contrasting().copy(alpha = 0.6f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(text = "Tap to type", color = hintColor, fontSize = 30.sp)
                Text(text = "or add an image from the top bar", color = hintColor, fontSize = 15.sp)
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(onClick = ::close, contentDescription = "Close") {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (viewModel.canUndo) {
                        CircleIconButton(onClick = viewModel::undo, contentDescription = "Undo") {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = Color.White)
                        }
                    }
                    if (viewModel.canRedo) {
                        CircleIconButton(onClick = viewModel::redo, contentDescription = "Redo") {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = null, tint = Color.White)
                        }
                    }
                    CircleIconButton(
                        onClick = {
                            showPalette = false
                            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        contentDescription = "Add image"
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = Color.White)
                    }
                    CircleIconButton(onClick = { showPalette = !showPalette }, contentDescription = "Background color") {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = Color.White)
                    }
                    CircleIconButton(
                        onClick = {
                            showPalette = false
                            viewModel.startNewText()
                        },
                        contentDescription = "Add text"
                    ) {
                        Icon(Icons.Rounded.TextFields, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.End
            ) {
                AnimatedVisibility(
                    visible = showPalette,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    BackgroundColorRow(
                        selected = state.backgroundColor.takeIf { state.backgroundImageUri == null },
                        onSelect = viewModel::updateBackgroundColor
                    )
                }
                Spacer(Modifier.size(16.dp))
                FloatingActionButton(
                    onClick = {
                        showPalette = false
                        coroutineScope.launch {
                            try {
                                isSaving = true
                                val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                val uri = saveBitmapToLocalFile(context, bitmap)
                                onSave(uri.toString())
                            } catch (e: Exception) {
                                e.printStackTrace()
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    shape = CircleShape,
                    // The editor is always dark, so the save button is the inverse of the app's ink
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    modifier = Modifier.padding(end = 16.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Save")
                }
            }
        }

        // Bin appears where the close button was while a text is dragged, as in WhatsApp
        if (draggingTextId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .size(if (isOverTrash) 56.dp else 44.dp)
                    .background(if (isOverTrash) Color.Red else Color.Black.copy(alpha = 0.4f), CircleShape)
                    .onGloballyPositioned { trashBounds = it.boundsInRoot() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Drop here to delete", tint = Color.White)
            }
        }

        if (editingText != null) {
            TextEditLayer(
                overlay = editingText,
                onChange = viewModel::updateEditingText,
                onDone = viewModel::commitEditingText
            )
        }
    }

    if (showDiscardDialog) {
        RcDialog(
            title = "Discard changes?",
            onDismissRequest = { showDiscardDialog = false },
            confirmText = "Discard",
            onConfirm = {
                showDiscardDialog = false
                onBack()
            },
            dismissText = "Cancel"
        )
    }
}

@Composable
private fun CanvasText(
    overlay: TextOverlay,
    isOverTrash: Boolean,
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onTransform: (pan: Offset, zoom: Float, rotation: Float, pointerInRoot: Offset) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }

    OverlayText(
        overlay = overlay,
        modifier = modifier
            .graphicsLayer {
                translationX = overlay.offset.x
                translationY = overlay.offset.y
                // Shrink and fade over the bin to show it will be deleted
                val trashFactor = if (isOverTrash) 0.4f else 1f
                scaleX = overlay.scale * trashFactor
                scaleY = overlay.scale * trashFactor
                alpha = if (isOverTrash) 0.6f else 1f
                rotationZ = overlay.rotation
            }
            .onGloballyPositioned { coordinates[0] = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var transforming = false
                    var slop = Offset.Zero
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        val rotation = event.calculateRotation()
                        if (!transforming) {
                            slop += pan
                            if (abs(slop.x) + abs(slop.y) > viewConfiguration.touchSlop ||
                                event.changes.size > 1
                            ) {
                                transforming = true
                                currentOnDragStart()
                            }
                        }
                        if (transforming) {
                            val pointer = event.changes.first().position
                            val pointerInRoot = coordinates[0]?.takeIf { it.isAttached }?.localToRoot(pointer) ?: Offset.Unspecified
                            currentOnTransform(pan, zoom, rotation, pointerInRoot)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (transforming) currentOnDragEnd() else currentOnTap()
                }
            }
    )
}

@Composable
private fun BackgroundColorRow(selected: Color?, onSelect: (Color) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(statusBackgroundColors) { color ->
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color, CircleShape)
                    .border(2.dp, if (color == selected) Color.White else Color.White.copy(alpha = 0.3f), CircleShape)
                    .clickable { onSelect(color) },
                contentAlignment = Alignment.Center
            ) {
                if (color == selected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.width(20.dp))
                }
            }
        }
    }
}

private fun saveBitmapToLocalFile(context: Context, bitmap: Bitmap): Uri {
    val filename = "overlay_${UUID.randomUUID()}.jpg"
    val file = File(context.filesDir, filename)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
    }
    return Uri.fromFile(file)
}
