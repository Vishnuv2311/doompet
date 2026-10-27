package dev.vishnuv.realitycheck.ui.builder

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

// Builds a scene from the user's own images: stage images from untouched to final, what gets thrown,
// an optional mark, and where on the target hits land
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuilderScreen(onDone: (String?) -> Unit, model: BuilderViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    var picking by remember { mutableStateOf<Slot?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = picking
        if (uri != null && slot != null) model.pick(slot, uri)
        picking = null
    }
    fun pick(slot: Slot) {
        picking = slot
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onDone(null) }) { Text("Back") }
            Text("New scene", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Use images with a transparent background, all drawn from the same angle and size, so the swap between stages doesn't jump.")
        OutlinedTextField(
            value = state.name,
            onValueChange = model::setName,
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Slot.entries.forEach { slot ->
            // A blink frame shows up once its stage has an image
            if (slot.parent != null && slot.parent !in state.images) return@forEach
            SlotRow(slot, state.thumbs[slot], picked = slot in state.images, onPick = { pick(slot) }, onClear = { model.clear(slot) })
        }
        Text("How it lives", style = MaterialTheme.typography.titleMedium)
        Text("Between hits it moves now and then. Blink frames (eyes closed, a flag flipped) are swapped in for a moment.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LifeChoice.entries.forEach { l ->
                FilterChip(selected = state.life == l, onClick = { model.setLife(l) }, label = { Text(l.label) })
            }
        }
        Text("How it flies", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !state.alongPath, onClick = { model.setAlongPath(false) }, label = { Text("Tumbles (stone, ball)") })
            FilterChip(selected = state.alongPath, onClick = { model.setAlongPath(true) }, label = { Text("Nose first (arrow, dart)") })
        }
        if (state.alongPath) {
            Text("In your image, the front points:")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArtDirection.entries.forEach { d ->
                    FilterChip(selected = state.artDirection == d, onClick = { model.setArtDirection(d) }, label = { Text(d.label) })
                }
            }
        }
        state.thumbs[Slot.START]?.let { start ->
            Text("Where hits land", style = MaterialTheme.typography.titleMedium)
            Text("Drag the corners to cover the part that should get hit.")
            HitRegionEditor(start, state.region, model::setRegion)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.missing.isNotEmpty()) Text("To save, add: ${state.missing.joinToString(", ")}")
        Button(onClick = { model.save { onDone(it) } }, enabled = state.canSave) {
            if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save scene")
        }
    }
}

@Composable
private fun SlotRow(slot: Slot, thumb: ImageBitmap?, picked: Boolean, onPick: () -> Unit, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) Image(thumb, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(64.dp))
        }
        Column(Modifier.weight(1f)) { Text(slot.label) }
        if (picked && !slot.required) TextButton(onClick = onClear) { Text("Clear") }
        OutlinedButton(onClick = onPick) { Text(if (picked) "Change" else "Pick") }
    }
}

// The start image with a rectangle whose nearest corner follows the finger
@Composable
private fun HitRegionEditor(image: ImageBitmap, region: List<Float>, onChange: (List<Float>) -> Unit) {
    val current by rememberUpdatedState(region)
    var corner by remember { mutableStateOf(-1) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(image.width.toFloat() / image.height)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFBDBDBD))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { at ->
                        val (l, t, r, b) = current
                        val corners = listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))
                            .map { Offset(it.x * size.width, it.y * size.height) }
                        corner = corners.indices.minBy { (corners[it] - at).getDistance() }
                    },
                    onDrag = { change, _ ->
                        val x = (change.position.x / size.width).coerceIn(0f, 1f)
                        val y = (change.position.y / size.height).coerceIn(0f, 1f)
                        var (l, t, r, b) = current
                        when (corner) {
                            0 -> { l = minOf(x, r - MIN_SIDE); t = minOf(y, b - MIN_SIDE) }
                            1 -> { r = maxOf(x, l + MIN_SIDE); t = minOf(y, b - MIN_SIDE) }
                            2 -> { l = minOf(x, r - MIN_SIDE); b = maxOf(y, t + MIN_SIDE) }
                            3 -> { r = maxOf(x, l + MIN_SIDE); b = maxOf(y, t + MIN_SIDE) }
                        }
                        onChange(listOf(l.coerceAtLeast(0f), t.coerceAtLeast(0f), r.coerceAtMost(1f), b.coerceAtMost(1f)))
                    },
                )
            },
    ) {
        drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), dstOffset = IntOffset.Zero)
        val (l, t, r, b) = region
        val topLeft = Offset(l * size.width, t * size.height)
        val box = Size((r - l) * size.width, (b - t) * size.height)
        drawRect(Color(0x55E53935), topLeft, box)
        drawRect(Color(0xFFE53935), topLeft, box, style = Stroke(width = 3.dp.toPx()))
        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
            drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(it.x * size.width, it.y * size.height))
            drawCircle(Color(0xFFE53935), radius = 7.dp.toPx(), center = Offset(it.x * size.width, it.y * size.height))
        }
    }
}

private const val MIN_SIDE = 0.05f
