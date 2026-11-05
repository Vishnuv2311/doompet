package dev.vishnuv.realitycheck.overlay

import dev.vishnuv.realitycheck.overlay.StillKind.CAR
import dev.vishnuv.realitycheck.overlay.StillKind.FRAMES
import dev.vishnuv.realitycheck.overlay.StillKind.PET
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.Stage
import dev.vishnuv.realitycheck.scene.frames.showing
import dev.vishnuv.realitycheck.scene.frames.testScene
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneStillTest {
    @Test fun `each stage's still is the first entry of its idle clip`() {
        assertEquals(listOf(0, 4, 8), stillFrames(testScene()))
    }

    @Test fun `a pet has five idle stills, then dead at the limit`() {
        assertEquals(4, stillIndex(PET, null, 29, 30))
        assertEquals(5, stillIndex(PET, null, 30, 30))
    }

    @Test fun `the car is intact until the limit`() {
        assertEquals(0, stillIndex(CAR, null, 29, 30))
        assertEquals(1, stillIndex(CAR, null, 30, 30))
    }

    @Test fun `a frame scene's still follows its stages`() {
        val scene = testScene()
        assertEquals(0, stillIndex(FRAMES, scene, 0, 30))
        assertEquals(1, stillIndex(FRAMES, scene, 15, 30))
        assertEquals(2, stillIndex(FRAMES, scene, 30, 30))
    }

    @Test fun `a missing pack draws the cat`() {
        assertEquals(PET, stillKindFor(SceneRef.Installed("x"), packExists = false))
        assertEquals(FRAMES, stillKindFor(SceneRef.Installed("x"), true))
        assertEquals(CAR, stillKindFor(SceneChoice.CAR.ref, true))
        assertEquals(PET, stillKindFor(SceneChoice.PANDA.ref, true))
        assertEquals(FRAMES, stillKindFor(SceneChoice.BABY.ref, true))
        assertEquals(FRAMES, stillKindFor(SceneRef.Lab("y"), true))
    }

    @Test fun framesShownMovesTheStill() {
        // idle0 is frames 0 and 1; frame 0 weighs least, so at the fewest frames idle0 plays frame 1
        val scene = testScene().copy(
            weights = (0 until 12).map { if (it == 0) 10 else 100 },
            stages = listOf(Stage(0f, "idle1"), Stage(1f, "idle0")),
        )
        assertEquals(0, stillFrames(scene).last())
        assertEquals(1, stillFrames(scene.showing(1)).last())
    }
}
