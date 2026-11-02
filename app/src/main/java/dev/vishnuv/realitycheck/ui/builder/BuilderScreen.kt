package dev.vishnuv.realitycheck.ui.builder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import java.io.File
import kotlinx.coroutines.launch

// A new scene: made by Our AI, or brought in from the user's own. remaking: the installed scene whose whole
// scene is being made again.
@Composable
fun BuilderScreen(
    onDone: (String?) -> Unit,
    remaking: String? = null,
    onFixFrames: ((String) -> Unit)? = null,
    onImport: () -> Unit = {},
    // Pictures were shared in from another app
    startOnYourAi: Boolean = false,
) {
    var ourAi by remember { mutableStateOf(!startOnYourAi) }
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onDone(null) }) { Text("Back") }
            Text(if (remaking != null) "Remake whole scene" else "New scene", style = MaterialTheme.typography.headlineSmall)
        }
        if (remaking == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = ourAi, onClick = { ourAi = true }, label = { Text("Our AI") })
                FilterChip(selected = !ourAi, onClick = { ourAi = false }, label = { Text("Your AI") })
            }
        }
        if (ourAi || remaking != null) OurAiTab(remaking, onDone, onFixFrames) else YourAiTab(onDone, onImport)
    }
}

// Builds a scene from the user's own images: stage images from untouched to final, what gets thrown,
// an optional mark, and where on the target hits land. The images can come from ChatGPT or Gemini
// through the prompt kit; whatever comes back waits on a tray until the user puts it in a slot.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotBuilder(onDone: (String?) -> Unit, model: BuilderViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val tray by model.tray.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var assigning by remember { mutableStateOf<File?>(null) }
    var previewing by remember { mutableStateOf(false) }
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
    val kitPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val photo = runCatching { model.kitPhoto(uri) }.getOrNull()
            if (photo == null) Toast.makeText(context, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
            else sendToAi(context, state.kit.ai, photo, PromptKit.prompt(state.kitInput))
        }
    }
    // OurAi.start downscales the photo and drops its metadata before uploading it
    val ourAiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.startOurAi(uri)
    }
    // "Your images are ready" comes as a notification. Asked before the picker opens, whatever the answer:
    // both at once leave the picked photo behind the permission dialog.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        ourAiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val bulkPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BULK)) { uris ->
        if (uris.isNotEmpty()) model.addImages(uris)
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Use images with a transparent background, all drawn from the same angle and size, so the swap between stages doesn't jump.")
        OutlinedTextField(
            value = state.name,
            onValueChange = model::setName,
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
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
        KitCard(
            state = state,
            signInReady = model.signInReady,
            onChange = model::setKit,
            onOurAi = model::useOurAi,
            onSignIn = { model.signIn(context) },
            onSend = { kitPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onMake = {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else ourAiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onCopy = {
                copyPrompt(context, PromptKit.prompt(state.kitInput))
                Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
            },
        )
        Text("Images", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { bulkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("Add saved images")
            }
            OutlinedButton(onClick = {
                val uri = clipboardImage(context)
                if (uri == null) Toast.makeText(context, "No image on the clipboard", Toast.LENGTH_SHORT).show()
                else model.addImages(listOf(uri))
            }) { Text("Paste") }
        }
        if (tray.isNotEmpty()) {
            Text("Tap an image to choose where it goes.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tray.forEach { (file, thumb) ->
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { assigning = file },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (thumb != null) Image(thumb, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(72.dp))
                        else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
        Slot.entries.forEach { slot ->
            // A blink frame shows up once its stage has an image
            if (slot.parent != null && slot.parent !in state.images) return@forEach
            SlotRow(slot, state.thumbs[slot], picked = slot in state.images, onPick = { pick(slot) }, onClear = { model.clear(slot) })
        }
        state.thumbs[Slot.START]?.let { start ->
            Text("Where hits land", style = MaterialTheme.typography.titleMedium)
            Text("Drag the corners to cover the part that should get hit.")
            HitRegionEditor(start, state.region, model::setRegion)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.missing.isNotEmpty()) Text("To save, add: ${state.missing.joinToString(", ")}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { previewing = true }, enabled = state.canPreview) { Text("Preview") }
            Button(onClick = { model.save { onDone(it) } }, enabled = state.canSave) {
                if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save scene")
            }
        }
    }

    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })

    assigning?.let { file ->
        AssignDialog(
            state = state,
            hint = model.hint(file),
            onAssign = { slot -> model.assign(file, slot); assigning = null },
            onDiscard = { model.discard(file); assigning = null },
            onDismiss = { assigning = null },
        )
    }
}

// Describe the photo and what gets thrown, then either send the photo with a prompt to the user's own AI
// app (free), or let Our AI make the images (one credit)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitCard(
    state: BuilderState,
    signInReady: Boolean,
    onChange: (KitInput) -> Unit,
    onOurAi: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onSend: () -> Unit,
    onMake: () -> Unit,
    onCopy: () -> Unit,
) {
    val kit = state.kit
    val maker = if (state.ourAi) "Our AI" else kit.ai.label
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Make the images with AI", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitAi.entries.forEach { ai ->
                    FilterChip(
                        selected = !state.ourAi && kit.ai == ai,
                        onClick = { onOurAi(false); onChange(kit.copy(ai = ai)) },
                        label = { Text(ai.label) },
                    )
                }
                FilterChip(selected = state.ourAi, onClick = { onOurAi(true) }, label = { Text("Our AI") })
            }
            Text(
                if (state.ourAi) "DoomPet's AI draws every image from your photo, no other app needed. One scene costs one credit."
                else "Free with your own ${kit.ai.label}. DoomPet sends your photo with a prompt; ${kit.ai.label} draws every image.",
            )
            OutlinedTextField(
                value = kit.subject,
                onValueChange = { onChange(kit.copy(subject = it.take(60))) },
                label = { Text("What's in your photo?") },
                placeholder = { Text("my red car") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = kit.thrown,
                onValueChange = { onChange(kit.copy(thrown = it.take(60))) },
                label = { Text("What gets thrown at it?") },
                placeholder = { Text("stones") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Style")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitStyle.entries.forEach { st ->
                    FilterChip(selected = kit.style == st, onClick = { onChange(kit.copy(style = st)) }, label = { Text(st.label) })
                }
            }
            Text("Images between Start and Final")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..3).forEach { n ->
                    FilterChip(selected = kit.middles == n, onClick = { onChange(kit.copy(middles = n)) }, label = { Text("$n") })
                }
            }
            if (state.life != LifeChoice.STILL) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = kit.blinks, onCheckedChange = { onChange(kit.copy(blinks = it)) })
                    Text("Blink frames too")
                }
            }
            Text("$maker will make: " + PromptKit.slots(state.kitInput).joinToString(", ") { PromptKit.name(it) })
            if (state.ourAi) OurAiActions(state, signInReady, onSignIn, onMake)
            else {
                Button(onClick = onSend, enabled = kit.ready) { Text("Pick your photo and open ${kit.ai.label}") }
                TextButton(onClick = onCopy, enabled = kit.ready) { Text("Copy the prompt only") }
                Text(
                    "In ${kit.ai.label}, say \"next\" after each image. ${kit.ai.sendBack}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

// Sign in, then spend a credit; the job's progress shows here and its images land on the tray
@Composable
private fun OurAiActions(state: BuilderState, signInReady: Boolean, onSignIn: () -> Unit, onMake: () -> Unit) {
    val job = state.job
    val busy = state.starting || job?.running == true
    when {
        !signInReady -> Text("Our AI isn't available in this version yet.")
        !state.signedIn -> Button(onClick = onSignIn) { Text("Sign in with Google") }
        else -> {
            val credits = state.credits
            Text(if (credits == null) "Credits: …" else "Credits: $credits")
            Button(onClick = onMake, enabled = state.kit.ready && !busy && (credits ?: 0) > 0) {
                Text("Pick your photo and make it (1 credit)")
            }
            if (credits == 0) Text("No credits left. Buy a pack on the home screen.", style = MaterialTheme.typography.bodySmall)
        }
    }
    when {
        state.starting -> Text("Sending your photo…")
        job == null -> {}
        job.running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Making your images. They land on the tray below, even if you close DoomPet.")
        }
        job.status == "done" -> Text("Done. Your images are on the tray below.")
        else -> Text(
            (job.error ?: "Couldn't make your scene").trimEnd('.') + "." + if (job.refunded) " Your credit is back." else "",
            color = MaterialTheme.colorScheme.error,
        )
    }
}

// Where an incoming image goes. The likely slot comes first; nothing is placed without a tap.
@Composable
private fun AssignDialog(state: BuilderState, hint: Slot?, onAssign: (Slot) -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    // What Our AI made it for comes first; otherwise the next image the AI would make
    val suggested = hint ?: state.suggestedSlot
    val slots = listOfNotNull(suggested) + state.assignable.filter { it != suggested }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use this image as") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                slots.forEach { slot ->
                    val note = when {
                        slot == suggested -> if (hint != null) " (made for this)" else " (next)"
                        slot in state.images -> " (replace)"
                        else -> ""
                    }
                    TextButton(onClick = { onAssign(slot) }) { Text(PromptKit.name(slot) + note) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        dismissButton = { TextButton(onClick = onDiscard) { Text("Remove") } },
    )
}

// Opens the AI app with the photo attached and the prompt typed in. The prompt also goes to the clipboard
// in case the app drops the text; without the app, the share sheet offers whatever can take both.
private fun sendToAi(context: Context, ai: KitAi, photo: Uri, prompt: String) {
    copyPrompt(context, prompt)
    val send = Intent(Intent.ACTION_SEND)
        .setType(context.contentResolver.getType(photo) ?: "image/*")
        .putExtra(Intent.EXTRA_STREAM, photo)
        .putExtra(Intent.EXTRA_TEXT, prompt)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent(send).setPackage(ai.packageName))
        if (!ai.takesText) Toast.makeText(context, "Prompt copied: paste it in ${ai.label}", Toast.LENGTH_LONG).show()
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(send, "Send to your AI"))
    }
}

internal fun copyPrompt(context: Context, prompt: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("DoomPet prompt", prompt))
}

// An image the user copied (an AI app's Copy, a browser's copy image)
internal fun clipboardImage(context: Context): Uri? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    if ((0 until clip.description.mimeTypeCount).none { clip.description.getMimeType(it).startsWith("image/") }) return null
    return (0 until clip.itemCount).firstNotNullOfOrNull { clip.getItemAt(it).uri }
}

private const val MAX_BULK = 12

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
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(image.width.toFloat() / image.height)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFBDBDBD))
            .pointerInput(Unit) {
                // Only a touch that starts on a corner handle moves it; any other touch is left to the page,
                // so scrolling past the editor can't drag the box
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val (l, t, r, b) = current
                    val corners = listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))
                        .map { Offset(it.x * size.width, it.y * size.height) }
                    val nearest = corners.indices.minBy { (corners[it] - down.position).getDistance() }
                    if ((corners[nearest] - down.position).getDistance() > HANDLE_REACH_DP.dp.toPx()) return@awaitEachGesture
                    down.consume()
                    drag(down.id) { change ->
                        change.consume()
                        val x = (change.position.x / size.width).coerceIn(0f, 1f)
                        val y = (change.position.y / size.height).coerceIn(0f, 1f)
                        var (l2, t2, r2, b2) = current
                        when (nearest) {
                            0 -> { l2 = minOf(x, r2 - MIN_SIDE); t2 = minOf(y, b2 - MIN_SIDE) }
                            1 -> { r2 = maxOf(x, l2 + MIN_SIDE); t2 = minOf(y, b2 - MIN_SIDE) }
                            2 -> { l2 = minOf(x, r2 - MIN_SIDE); b2 = maxOf(y, t2 + MIN_SIDE) }
                            3 -> { r2 = maxOf(x, l2 + MIN_SIDE); b2 = maxOf(y, t2 + MIN_SIDE) }
                        }
                        onChange(listOf(l2.coerceAtLeast(0f), t2.coerceAtLeast(0f), r2.coerceAtMost(1f), b2.coerceAtMost(1f)))
                    }
                }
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
// How far from a handle's centre a touch still grabs it
private const val HANDLE_REACH_DP = 28
