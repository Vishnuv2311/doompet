package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.PendingPack
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth

// The old home's scene picker, pushed as its own screen. The redesign of what is inside comes later.
@Composable
fun ScenesScreen(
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
    onCreateScene: () -> Unit,
    onImport: () -> Unit,
    onShare: (String) -> Unit,
    onDelete: (String) -> Unit,
    // The picked scene is one of this phone's Our AI scenes, still on the server
    canFix: Boolean,
    onFix: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.safeDrawingPadding()) {
        RcTopBar(
            title = "Scenes",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp)) {
            RcCard(Modifier.rcContentWidth()) {
                ScenePicker(
                    scene = scene, packs = packs, packFrames = packFrames, labScenes = labScenes, preview = preview,
                    livingAlwaysOn = livingAlwaysOn, onLivingAlwaysOn = onLivingAlwaysOn,
                    framesShown = framesShown, onFramesShown = onFramesShown, onPickScene = onPickScene,
                    onCreateScene = onCreateScene, onImport = onImport, onShare = onShare, onDelete = onDelete,
                    canFix = canFix, onFix = onFix,
                )
            }
        }
    }
    ImportDialogs(pending, message, onConfirmImport, onDismissMessage)
}
