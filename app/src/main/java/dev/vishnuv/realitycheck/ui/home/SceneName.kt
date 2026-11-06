package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef

// The picked scene's name: a built-in pet, an installed pack or a test scene
// A pack that is gone plays the cat, so it is named for the cat once the packs are listed
fun sceneName(scene: SceneRef, packs: List<InstalledPack>, packsLoaded: Boolean, labScenes: List<LabScene>): String = when (scene) {
    is SceneRef.BuiltIn -> SceneChoice.from(scene).label
    is SceneRef.Installed -> packs.firstOrNull { it.localId == scene.localId }?.manifest?.name
        ?: if (packsLoaded) SceneChoice.CAT.label else str(R.string.builder_your_scene)
    is SceneRef.Lab -> labScenes.firstOrNull { it.id == scene.id }?.name ?: str(R.string.pet_look_test_scene)
}
