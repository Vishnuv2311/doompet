package dev.vishnuv.realitycheck.data

import dev.vishnuv.realitycheck.scene.SceneRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PickedSceneTest {
    private val ref = SceneRef.Installed("local-1234")

    // A redo keeps the same scene ref, and the service only rebuilds its overlay when this value changes
    @Test fun `a replaced scene counts as a change`() {
        assertNotEquals(PickedScene(ref, null, 1), PickedScene(ref, null, 2))
    }

    @Test fun `nothing else changed is no change`() {
        assertEquals(PickedScene(ref, 40, 1), PickedScene(ref, 40, 1))
    }
}
