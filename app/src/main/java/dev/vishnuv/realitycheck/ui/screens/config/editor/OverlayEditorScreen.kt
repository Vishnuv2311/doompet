package dev.vishnuv.realitycheck.ui.screens.config.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

val availableColors = listOf(
    Color.Black, Color.White, Color.Red, Color.Blue, Color.Green, Color.Yellow, Color.Cyan, Color.Magenta,
    Color(0xFF9C27B0), Color(0xFFFF9800), Color(0xFF607D8B), Color(0xFF795548)
)

val availableFonts = listOf(
    FontFamily.Default, FontFamily.Serif, FontFamily.SansSerif, FontFamily.Monospace, FontFamily.Cursive
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlayEditorScreen(
    initialImageUri: String? = null,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    viewModel: OverlayEditorViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // In Compose 1.7+, we can use rememberGraphicsLayer to capture the compose content
    val graphicsLayer = rememberGraphicsLayer()
    
    var isEditingText by remember { mutableStateOf(false) }
    var editingTextContent by remember { mutableStateOf("") }
    var isCapturing by remember { mutableStateOf(false) }
    
    val pickMedia = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.updateBackgroundImage(uri.toString())
            }
        }
    )

    LaunchedEffect(Unit) {
        if (initialImageUri != null) {
            viewModel.updateBackgroundImage(initialImageUri)
        } else if (state.textOverlays.isEmpty()) {
            viewModel.addTextOverlay()
        }
    }

    BackHandler {
        if (isEditingText) {
            isEditingText = false
            state.selectedTextId?.let { id ->
                viewModel.updateTextOverlay(id, editingTextContent)
            }
        } else {
            onBack()
        }
    }

    if (isEditingText) {
        // Full screen text editor mode
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.8f))
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Edit Text") },
                    navigationIcon = {
                        IconButton(onClick = { isEditingText = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            state.selectedTextId?.let { id ->
                                viewModel.updateTextOverlay(id, editingTextContent)
                            }
                            isEditingText = false
                        }) {
                            Icon(Icons.Rounded.Check, contentDescription = "Done")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White, actionIconContentColor = Color.White, navigationIconContentColor = Color.White)
                )
                
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TextField(
                        value = editingTextContent,
                        onValueChange = { editingTextContent = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(fontSize = 32.sp, textAlign = TextAlign.Center, color = Color.White),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.undo() }, enabled = viewModel.canUndo) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = viewModel.canRedo) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    if (state.backgroundImageUri != null) {
                        IconButton(onClick = { viewModel.addTextOverlay() }) {
                            Icon(Icons.Rounded.TextFields, contentDescription = "Add Text")
                        }
                    }
                    IconButton(onClick = {
                        coroutineScope.launch {
                            try {
                                isCapturing = true
                                // Small delay to let UI update and hide selection indicators
                                kotlinx.coroutines.delay(50)
                                val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                val uri = saveBitmapToLocalFile(context, bitmap)
                                onSave(uri.toString())
                            } catch (e: Exception) {
                                e.printStackTrace()
                            } finally {
                                isCapturing = false
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black.copy(alpha = 0.5f), actionIconContentColor = Color.White, navigationIconContentColor = Color.White)
            )
        },
        bottomBar = {
            BottomControls(
                state = state,
                viewModel = viewModel,
                onPickImage = {
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures {
                        viewModel.selectTextOverlay(null)
                    }
                }
        ) {
            // This is the area that gets drawn to bitmap
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(graphicsLayer)
                    }
            ) {
                // Background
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
                
                // Dim overlay so text is visible if image is bright
                if (state.backgroundImageUri != null) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                }

                // Texts
                state.textOverlays.forEach { textOverlay ->
                    val isSelected = textOverlay.id == state.selectedTextId && !isCapturing
                    
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                translationX = textOverlay.offset.x
                                translationY = textOverlay.offset.y
                                scaleX = textOverlay.scale
                                scaleY = textOverlay.scale
                                rotationZ = textOverlay.rotation
                            }
                            .pointerInput(textOverlay.id) {
                                detectTapGestures(
                                    onTap = {
                                        viewModel.selectTextOverlay(textOverlay.id)
                                    },
                                    onDoubleTap = {
                                        viewModel.selectTextOverlay(textOverlay.id)
                                        editingTextContent = textOverlay.text
                                        isEditingText = true
                                    }
                                )
                            }
                            .pointerInput(textOverlay.id) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    if (state.selectedTextId != textOverlay.id) {
                                        viewModel.selectTextOverlay(textOverlay.id)
                                    }
                                    viewModel.updateTextTransform(
                                        textOverlay.id,
                                        pan,
                                        zoom,
                                        rotation
                                    )
                                }
                            }
                            .then(
                                if (isSelected) Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                else Modifier
                            )
                            .padding(8.dp)
                    ) {
                        Text(
                            text = textOverlay.text.ifEmpty { if (isCapturing) "" else "Double tap to edit" },
                            color = textOverlay.color,
                            fontFamily = textOverlay.fontFamily,
                            fontSize = textOverlay.fontSizeSp.sp,
                            textAlign = TextAlign.Center
                        )
                        
                        // Delete button for selected text
                        if (isSelected) {
                            IconButton(
                                onClick = { viewModel.removeTextOverlay(textOverlay.id) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 16.dp, y = (-16).dp)
                                    .size(24.dp)
                                    .background(Color.Red, CircleShape)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BottomControls(state: OverlayState, viewModel: OverlayEditorViewModel, onPickImage: () -> Unit) {
    Surface(
        color = Color.Black.copy(alpha = 0.8f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Colors
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableColors) { color ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(1.dp, Color.White, CircleShape)
                            .clickable {
                                if (state.selectedTextId != null) {
                                    viewModel.updateTextColor(color)
                                } else {
                                    viewModel.updateBackgroundColor(color)
                                }
                            }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Fonts & Image & Size
            Row(verticalAlignment = Alignment.CenterVertically) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), 
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(availableFonts) { font ->
                        Text(
                            text = "Aa",
                            color = Color.White,
                            fontFamily = font,
                            fontSize = 24.sp,
                            modifier = Modifier.clickable {
                                if (state.selectedTextId != null) {
                                    viewModel.updateTextFont(font)
                                }
                            }
                        )
                    }
                    item {
                        IconButton(onClick = onPickImage) {
                            Icon(Icons.Rounded.Image, contentDescription = "Pick Image", tint = Color.White)
                        }
                    }
                }
                
                if (state.selectedTextId != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.updateFontSize(-2f) },
                            modifier = Modifier.size(32.dp).background(Color.White.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease", tint = Color.White)
                        }
                        state.textOverlays.find { it.id == state.selectedTextId }?.let {
                            Text(it.fontSizeSp.toInt().toString(), color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(
                            onClick = { viewModel.updateFontSize(2f) },
                            modifier = Modifier.size(32.dp).background(Color.White.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase", tint = Color.White)
                        }
                    }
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
