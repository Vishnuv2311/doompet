package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.png
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneDraftTest {
    private val scene = testScene()
    private val text = sceneJson.encodeToString(dev.vishnuv.realitycheck.scene.frames.SceneFile.serializer(), scene)
    private fun frames(n: Int = scene.frames.size) = List(n) { webpVp8x(64, 64) }

    private fun ok(pasted: String) = readSceneText(pasted) as SceneText.Ok
    private fun bad(pasted: String) = (readSceneText(pasted) as SceneText.Bad).problems

    @Test fun `plain JSON reads`() {
        assertEquals("Test", ok(text).scene.name)
    }

    @Test fun `JSON in a code fence with words around it reads`() {
        assertEquals("Test", ok("Here is your scene:\n```json\n$text\n```\nSay next when ready.").scene.name)
    }

    // A zip's plan is kept on disk and read at every open of the builder, so this crashed it each time
    @Test fun `brackets nested far too deep are a problem, not a crash`() {
        assertTrue(bad("{\"a\":" + "[".repeat(200_000) + "}").isNotEmpty())
        assertTrue(bad("{\"frames\":" + "[".repeat(200_000) + "]".repeat(200_000) + "}").isNotEmpty())
    }

    @Test fun `words with no JSON are a problem, not a crash`() {
        assertTrue(bad("not json at all").isNotEmpty())
        assertTrue(bad("{ this is broken").isNotEmpty())
        assertTrue(bad("").isNotEmpty())
        assertTrue(bad("[1, 2]").isNotEmpty())
    }

    @Test fun `a scene breaking the format says why`() {
        val broken = text.replace("\"format\":1", "\"format\":9")
        assertTrue(bad(broken).joinToString().contains("format 9"))
    }

    @Test fun `frames named anything become the names a pack may hold`() {
        val renamed = text.replace("f000.webp", "a b.jpg").replace("f001.webp", "second.png")
        val read = ok(renamed)
        assertEquals(scene.frames, read.scene.frames)
        assertEquals(scene.clips, read.scene.clips)
    }

    @Test fun `fields the app doesn't know survive the rewrite`() {
        assertTrue(ok(text.replaceFirst("{", "{\"extra\":1,")).json.contains("\"extra\""))
    }

    @Test fun `the right frames make a frame pack`() {
        val read = buildDraftPack(ok(text).json, frames(), "draft-1234") as PackRead.Ok
        assertEquals(PackManifest.SCHEMA_FRAMES, read.pack.manifest.schema)
        assertEquals("Test", read.pack.manifest.name)
        assertEquals("draft-1234", read.pack.manifest.id)
    }

    @Test fun `the wrong number of frames says both numbers`() {
        val reason = (buildDraftPack(ok(text).json, frames(3), "draft-1234") as PackRead.Rejected).reason
        assertTrue(reason, reason.contains("12") && reason.contains("3"))
    }

    @Test fun `a frame that isn't WebP is rejected, not a crash`() {
        val mixed = frames().toMutableList().also { it[0] = png(64, 64) }
        assertTrue(buildDraftPack(ok(text).json, mixed, "draft-1234") is PackRead.Rejected)
    }
}
