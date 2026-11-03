package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef

// Frame scenes and the car fill their box, where a pet's art has padding, so at PET_MAX_DP they covered the
// home's count
const val FILL_MAX_DP = 210

// The largest the home's stage draws this scene, in dp
fun stageMaxDp(ref: SceneRef): Int =
    if (ref is SceneRef.BuiltIn && SceneChoice.from(ref).petRes != null) PET_MAX_DP else FILL_MAX_DP
