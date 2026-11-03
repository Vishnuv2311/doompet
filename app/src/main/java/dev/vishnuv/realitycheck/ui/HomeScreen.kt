package dev.vishnuv.realitycheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.scenes.ImportDialogs
import dev.vishnuv.realitycheck.ui.scenes.ScenePicker

@Composable
fun HomeScreen(
    trackingOn: Boolean,
    today: Int,
    limit: Int,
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
    // The picked scene is one of this phone's Our AI scenes, still on the server
    canFix: Boolean,
    onFix: (String) -> Unit,
) {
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
            Box(Modifier.padding(16.dp)) {
                ScenePicker(
                    scene = scene, packs = packs, packFrames = packFrames, labScenes = labScenes, preview = preview,
                    livingAlwaysOn = livingAlwaysOn, onLivingAlwaysOn = onLivingAlwaysOn,
                    framesShown = framesShown, onFramesShown = onFramesShown, onPickScene = onPickScene,
                    onCreateScene = onCreateScene, onImport = onImport, onShare = onShare, onDelete = onDelete,
                    canFix = canFix, onFix = onFix,
                )
            }
        }
        OurAiCard()
    }
    ImportDialogs(pending, message, onConfirmImport, onDismissMessage)
}
