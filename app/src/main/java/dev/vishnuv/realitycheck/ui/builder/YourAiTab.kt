package dev.vishnuv.realitycheck.ui.builder

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.cloud.YOUR_AI_FRAME_STOPS
import dev.vishnuv.realitycheck.pack.SceneText
import kotlinx.coroutines.launch

// A scene made with the user's own AI: copy the prompt, then bring back what it wrote and drew. Every frame is on
// screen, in the order it will play, before anything is saved.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YourAiTab(onDone: (String?) -> Unit, onImport: () -> Unit, model: YourAiViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) model.addImages(uris)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Free with your own AI app. Copy a prompt into it, then bring back what it makes.")
        OutlinedTextField(
            value = state.description,
            onValueChange = model::setDescription,
            label = { Text("What's the scene?") },
            placeholder = { Text("my red car, people throw stones at it") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Style")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitStyle.entries.forEach { style ->
                FilterChip(selected = state.style == style, onClick = { model.setStyle(style) }, label = { Text(style.label) })
            }
        }
        Text("Frames")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YOUR_AI_FRAME_STOPS.forEach { frames ->
                FilterChip(selected = state.frames == frames, onClick = { model.setFrames(frames) }, label = { Text("$frames") })
            }
        }
        Button(
            onClick = {
                scope.launch {
                    copyPrompt(context, model.prompt())
                    Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
                }
            },
            enabled = state.description.isNotBlank(),
        ) { Text("Copy the prompt") }

        Text("Bring it back", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.pasted,
            onValueChange = model::setPasted,
            label = { Text("Paste the scene's JSON") },
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        when (val text = state.text) {
            is SceneText.Bad -> Text(text.problems.joinToString("\n"), color = MaterialTheme.colorScheme.error)
            is SceneText.Ok -> Text("“${text.scene.name}”, ${text.scene.frames.size} frames")
            null -> {}
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("Add saved images")
            }
            OutlinedButton(onClick = {
                val uri = clipboardImage(context)
                if (uri == null) Toast.makeText(context, "No image on the clipboard", Toast.LENGTH_SHORT).show()
                else model.addImages(listOf(uri))
            }) { Text("Paste image") }
        }
        Frames(state, onTap = model::tap)
        if (state.selected != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tap another frame to swap them.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = model::removeSelected) { Text("Remove") }
            }
        }
        val wanted = state.wanted
        if (wanted != null) Text("${state.images.size} of $wanted frames")
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { previewing = true }, enabled = state.canSave) { Text("Preview") }
            Button(onClick = { model.save { onDone(it) } }, enabled = state.canSave) {
                if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save scene")
            }
        }
        TextButton(onClick = onImport) { Text("Or import a .doompet file") }
    }
    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Frames(state: YourAiState, onTap: (java.io.File) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.images.forEachIndexed { i, file ->
            val on = file == state.selected
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(FRAME_DP.dp).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .clickable { onTap(file) },
                    contentAlignment = Alignment.Center,
                ) {
                    val thumb = state.thumbs[file]
                    if (thumb != null) Image(thumb, contentDescription = "Frame ${i + 1}", modifier = Modifier.size(FRAME_DP.dp))
                    else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                Text("${i + 1}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private const val FRAME_DP = 72
// PickMultipleVisualMedia refuses more than the system's limit, which is 100 on some phones. More can be added after.
private const val MAX_PICK = 50
