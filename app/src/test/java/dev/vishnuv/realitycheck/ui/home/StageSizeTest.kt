package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef
import org.junit.Assert.assertEquals
import org.junit.Test

class StageSizeTest {
    @Test fun petsKeepTheirSize() {
        for (pet in listOf(SceneChoice.CAT, SceneChoice.DOG, SceneChoice.BUNNY, SceneChoice.PANDA)) assertEquals(260, stageMaxDp(pet.ref))
    }

    @Test fun scenesThatFillTheirBoxAreSmaller() {
        assertEquals(210, stageMaxDp(SceneChoice.CAR.ref))
        assertEquals(210, stageMaxDp(SceneRef.Installed("a")))
        assertEquals(210, stageMaxDp(SceneRef.Lab("b")))
    }
}
