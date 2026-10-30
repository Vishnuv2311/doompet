package dev.vishnuv.realitycheck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.ScenePreviewDialog
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    trackingOn: Boolean,
    today: Int,
    limit: Int,
    scene: SceneRef,
    packs: List<InstalledPack>,
    // Test scenes, only in debug and profile builds
    labScenes: List<LabScene>,
    preview: suspend (SceneRef, Int) -> PreparedScene,
    livingAlwaysOn: Boolean,
    onLivingAlwaysOn: (Boolean) -> Unit,
    // The picked scene's frames shown (null: all of them)
    framesShown: Int?,
    onFramesShown: (Int?) -> Unit,
    message: String?,
    pending: PendingPack?,
    onConfirmImport: (Boolean) -> Unit,
    onDismissMessage: () -> Unit,
    onPickScene: (SceneRef) -> Unit,
    onTurnOn: () -> Unit,
    onChangeLimit: (Int) -> Unit,
    onCreateScene: () -> Unit,
    onImport: () -> Unit,
    onShare: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var previewing by remember { mutableStateOf<SceneRef?>(null) }
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("DoomPet", style = MaterialTheme.typography.headlineMedium)
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (trackingOn) "Reel tracking is on" else "Reel tracking is off", style = MaterialTheme.typography.titleMedium)
                if (!trackingOn) {
                    Text("Turn on DoomPet in Accessibility settings so it can count reels in Instagram and YouTube.")
                    Button(onClick = onTurnOn) { Text("Open Accessibility settings") }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Today: $today of $limit reels", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Daily limit")
                    OutlinedButton(onClick = { onChangeLimit(-5) }) { Text("−5") }
                    Text("$limit")
                    OutlinedButton(onClick = { onChangeLimit(5) }) { Text("+5") }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scene", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SceneChoice.entries.forEach { choice ->
                        FilterChip(selected = choice.ref == scene, onClick = { onPickScene(choice.ref) }, label = { Text(choice.label) })
                    }
                    packs.forEach { pack ->
                        val ref = SceneRef.Installed(pack.localId)
                        FilterChip(selected = ref == scene, onClick = { onPickScene(ref) }, label = { Text(pack.manifest.name) })
                    }
                }
                val picked = packs.firstOrNull { SceneRef.Installed(it.localId) == scene }
                if (picked != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onShare(picked.localId) }) { Text("Share") }
                        OutlinedButton(onClick = { onDelete(picked.localId) }) { Text("Delete") }
                    }
                }
                if (labScenes.isNotEmpty()) {
                    Text("Test scenes", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        labScenes.forEach { lab ->
                            val ref = SceneRef.Lab(lab.id)
                            FilterChip(selected = ref == scene, onClick = { onPickScene(ref) }, label = { Text(lab.name) })
                        }
                    }
                    if (scene is SceneRef.Lab) {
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
                        labScenes.firstOrNull { SceneRef.Lab(it.id) == scene }?.takeIf { it.fewest < it.frames }?.let {
                            FramesShown(it, framesShown, onFramesShown)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCreateScene) { Text("Create a scene") }
                    OutlinedButton(onClick = onImport) { Text("Import") }
                }
            }
        }
        OurAiCard()
    }
    previewing?.let { ref -> ScenePreviewDialog(prepare = { px -> preview(ref, px) }, onDismiss = { previewing = null }) }
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { onConfirmImport(false) },
            title = { Text("Add “${pending.pack.manifest.name}”?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This scene came from outside DoomPet. It will show over your reel apps.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pending.previews.forEach { Image(it, contentDescription = null, modifier = Modifier.size(72.dp)) }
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
private fun FramesShown(lab: LabScene, framesShown: Int?, onFramesShown: (Int?) -> Unit) {
    var value by remember(lab.id, framesShown) { mutableFloatStateOf((framesShown ?: lab.frames).coerceIn(lab.fewest, lab.frames).toFloat()) }
    Column {
        Text("Frames shown: ${value.roundToInt()} of ${lab.frames}")
        Text("Fewer frames move less smoothly and draw less, which saves battery.", style = MaterialTheme.typography.bodySmall)
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = lab.fewest.toFloat()..lab.frames.toFloat(),
            steps = (lab.frames - lab.fewest - 1).coerceAtLeast(0),
            onValueChangeFinished = { value.roundToInt().let { onFramesShown(if (it >= lab.frames) null else it) } },
        )
    }
}
