package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.PendingPack
import dev.vishnuv.realitycheck.ui.builder.ScenePreviewDialog
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt

// The scene picker the old home had, shared by it and the Scenes screen: the choices, the picked scene's
// actions, the frame scene's switch and slider, and the Create and Import buttons. Padding and the card
// around it are the caller's.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScenePicker(
    scene: SceneRef,
    packs: List<InstalledPack>,
    // The frames each installed frame pack can show, by local id
    packFrames: Map<String, FrameRange>,
    // Test scenes, only in debug and profile builds
    labScenes: List<LabScene>,
    preview: suspend (SceneRef, Int) -> PreparedScene,
    livingAlwaysOn: Boolean,
    onLivingAlwaysOn: (Boolean) -> Unit,
    // The picked scene's frames shown (null: all of them)
    framesShown: Int?,
    onFramesShown: (Int?) -> Unit,
    onPickScene: (SceneRef) -> Unit,
    onCreateScene: () -> Unit,
    onImport: () -> Unit,
    onShare: (String) -> Unit,
    onDelete: (String) -> Unit,
    // The picked scene is one of this phone's Our AI scenes, still on the server
    canFix: Boolean,
    onFix: (String) -> Unit,
) {
    var previewing by remember { mutableStateOf<SceneRef?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Scene", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SceneChoice.entries.forEach { choice ->
                SceneChip(choice.label, choice.ref == scene) { onPickScene(choice.ref) }
            }
            packs.forEach { pack ->
                val ref = SceneRef.Installed(pack.localId)
                SceneChip(pack.manifest.name, ref == scene) { onPickScene(ref) }
            }
        }
        val picked = packs.firstOrNull { SceneRef.Installed(it.localId) == scene }
        if (picked != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onShare(picked.localId) }) { Text("Share") }
                OutlinedButton(onClick = { onDelete(picked.localId) }) { Text("Delete") }
                if (canFix) OutlinedButton(onClick = { onFix(picked.localId) }) { Text("Fix frames") }
            }
        }
        if (labScenes.isNotEmpty()) {
            Text("Test scenes", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labScenes.forEach { lab ->
                    val ref = SceneRef.Lab(lab.id)
                    SceneChip(lab.name, ref == scene) { onPickScene(ref) }
                }
            }
        }
        val range = when (scene) {
            is SceneRef.Lab -> labScenes.firstOrNull { it.id == scene.id }?.range
            is SceneRef.Installed -> packFrames[scene.localId]
            is SceneRef.BuiltIn -> null
        }
        if (range != null) {
            OutlinedButton(onClick = { previewing = scene }) { Text("Preview") }
            // Only frame scenes move between reels, so the switch shows with one picked
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Keep scenes moving")
                    Text(
                        "Scenes move a little all the time, not just for 10 s after each reel. Uses more battery.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = livingAlwaysOn, onCheckedChange = onLivingAlwaysOn)
            }
            if (range.fewest < range.frames) FramesShown(scene.encode(), range, framesShown, onFramesShown)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onCreateScene) { Text("Create a scene") }
            OutlinedButton(onClick = onImport) { Text("Import") }
        }
    }
    previewing?.let { ref -> ScenePreviewDialog(prepare = { px -> preview(ref, px) }, onDismiss = { previewing = null }) }
}

// The picked scene is ink with onInk, as the Settings theme picker's selected pill; the rest are cards
@Composable
private fun SceneChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = c.card,
            labelColor = c.textPrimary,
            selectedContainerColor = c.ink,
            selectedLabelColor = c.onInk,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = c.border,
            selectedBorderColor = c.ink,
        ),
    )
}

// The dialogs the picker's Import leads to: the pack to confirm, and why a file was refused
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportDialogs(
    pending: PendingPack?,
    message: String?,
    onConfirmImport: (Boolean) -> Unit,
    onDismissMessage: () -> Unit,
) {
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { onConfirmImport(false) },
            title = { Text("Add “${pending.pack.manifest.name}”?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This scene came from outside DoomPet. It will show over your reel apps.")
                    if (pending.pack.scene != null) Text("${pending.previews.size} frames")
                    // A frame scene can have 300 of these, and every one has to be reachable
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pending.previews.forEach { Image(it, contentDescription = null, modifier = Modifier.size(72.dp)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onConfirmImport(true) }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { onConfirmImport(false) }) { Text("Cancel") } },
        )
    }
    if (message != null) {
        AlertDialog(
            onDismissRequest = onDismissMessage,
            confirmButton = { TextButton(onClick = onDismissMessage) { Text("OK") } },
            text = { Text(message) },
        )
    }
}

// How many of a frame scene's frames show, from all down to the fewest that keep every clip. Saved when
// the slider is let go; all of them is saved as none, so the scene plays as made.
@Composable
private fun FramesShown(key: String, range: FrameRange, framesShown: Int?, onFramesShown: (Int?) -> Unit) {
    var value by remember(key, framesShown) { mutableFloatStateOf((framesShown ?: range.frames).coerceIn(range.fewest, range.frames).toFloat()) }
    Column {
        Text("Frames shown: ${value.roundToInt()} of ${range.frames}")
        Text("Fewer frames move less smoothly and draw less, which saves battery.", style = MaterialTheme.typography.bodySmall)
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = range.fewest.toFloat()..range.frames.toFloat(),
            steps = (range.frames - range.fewest - 1).coerceAtLeast(0),
            onValueChangeFinished = { value.roundToInt().let { onFramesShown(if (it >= range.frames) null else it) } },
        )
    }
}
