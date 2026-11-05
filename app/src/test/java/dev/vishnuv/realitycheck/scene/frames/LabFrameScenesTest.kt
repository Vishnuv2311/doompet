package dev.vishnuv.realitycheck.scene.frames

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class LabFrameScenesTest {
    // Every bundled frame scene parses with no problems and all its frames exist
    @Test fun `every bundled frame scene is valid`() {
        val dir = File("src/labScenes/assets/scenes")
        val ids = dir.list()?.sorted().orEmpty()
        assertTrue("no scenes in $dir", ids.size >= 4)
        for (id in ids) {
            val parsed = parseScene(File(dir, "$id/scene.json").readText())
            assertTrue("$id: $parsed", parsed is ParsedScene.Ok)
            (parsed as ParsedScene.Ok).scene.frames.forEach { assertTrue("$id/$it", File(dir, "$id/$it").isFile) }
            assertTrue(id, id.matches(Regex("[a-z]{1,32}"))) // SceneRef.Lab ids
        }
    }

    // Every built-in frame scene (SceneChoice.frames) is in every build's assets, parses, and has all its frames
    @Test fun `every built-in frame scene is valid`() {
        val dir = File("src/main/assets/builtin")
        val ids = dev.vishnuv.realitycheck.overlay.SceneChoice.entries.mapNotNull { it.frames }
        assertTrue(ids.isNotEmpty())
        for (id in ids) {
            val parsed = parseScene(File(dir, "$id/scene.json").readText())
            assertTrue("$id: $parsed", parsed is ParsedScene.Ok)
            (parsed as ParsedScene.Ok).scene.frames.forEach { assertTrue("$id/$it", File(dir, "$id/$it").isFile) }
        }
    }
}
