package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackManifest
import dev.vishnuv.realitycheck.scene.SceneRef
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneNameTest {
    private val packs = listOf(InstalledPack("a1", PackManifest(id = "m-a1", name = "Sad Pigeon")))
    private val labs = listOf(LabScene("dog", "Dog lab", FrameRange(4, 2)))

    @Test
    fun builtInIsItsLabel() {
        val ref = SceneChoice.CAT.ref
        assertEquals(SceneChoice.CAT.label, sceneName(ref, emptyList(), false, emptyList()))
    }

    @Test
    fun installedPackIsItsManifestName() {
        assertEquals("Sad Pigeon", sceneName(SceneRef.Installed("a1"), packs, true, emptyList()))
    }

    @Test
    fun missingPackIsTheCatOnceListed() {
        assertEquals(SceneChoice.CAT.label, sceneName(SceneRef.Installed("gone"), packs, true, emptyList()))
        assertEquals("Your scene", sceneName(SceneRef.Installed("gone"), packs, false, emptyList()))
    }

    @Test
    fun testSceneIsItsNameOrAFallback() {
        assertEquals("Dog lab", sceneName(SceneRef.Lab("dog"), emptyList(), true, labs))
        assertEquals("Test scene", sceneName(SceneRef.Lab("nope"), emptyList(), true, labs))
    }
}
