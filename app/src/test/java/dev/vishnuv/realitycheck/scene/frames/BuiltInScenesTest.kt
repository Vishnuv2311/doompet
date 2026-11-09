package dev.vishnuv.realitycheck.scene.frames

import com.networknt.schema.InputFormat
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.ImageHeader
import dev.vishnuv.realitycheck.pack.PackManifest
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackWriter
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The built-in frame scenes (SceneChoice.frames) hold to everything a user's pack must: docs/scene-format's schema,
// and PackReader's checks (the frames and only the frames, WebP, 1 MiB a file, 1024 px a side). The scenes from
// tools/scenes also keep their shape: ten stages a ninth of the limit apart, each with its reaction.
class BuiltInScenesTest {
    private val dir = File("src/main/assets/builtin")
    private val ids = SceneChoice.entries.mapNotNull { it.frames }
    private val schema by lazy {
        JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(File("../docs/scene-format/scene.schema.json").readText())
    }

    private fun files(id: String): Map<String, ByteArray> =
        File(dir, id).listFiles().orEmpty().filter { !it.name.startsWith(".") }.sortedBy { it.name }.associate { it.name to it.readBytes() }

    private fun scene(id: String): SceneFile =
        (parseScene(File(dir, "$id/scene.json").readText()) as ParsedScene.Ok).scene

    @Test fun `every built-in frame scene passes the schema and reads as a pack`() {
        assertTrue(ids.isNotEmpty())
        for (id in ids) {
            val files = files(id)
            assertEquals(id, emptySet<Any>(), schema.validate(files.getValue("scene.json").decodeToString(), InputFormat.JSON))
            val zip = ByteArrayOutputStream().also { PackWriter.write(PackManifest(id = "builtin-check"), files, it) }.toByteArray()
            val read = PackReader.read(zip.inputStream())
            assertTrue("$id: $read", read is PackRead.Ok)
        }
    }

    @Test fun `the scenes from tools-scenes have ten stages a ninth of the limit apart`() {
        val made = SceneChoice.entries.filter { it.frames != null && it != SceneChoice.BABY }
        assertEquals(12, made.size)
        for (choice in made) {
            val scene = scene(choice.frames!!)
            assertEquals(choice.name, 10, scene.stages.size)
            scene.stages.forEachIndexed { i, s ->
                assertEquals("${choice.name} stage $i", i / 9f, s.from, 1e-6f)
                assertTrue("${choice.name} stage $i has no hit", s.hit != null)
                if (i > 0) assertTrue("${choice.name} stage $i has no enter", s.enter != null)
            }
        }
    }

    // FrameArt decodes a frame at its drawn size, never above its own, and holds at most 8 MiB of decoded frames.
    // At the 80 dp widget on a 3.5x screen every frame of every built-in fits at once, so nothing is decoded twice.
    @Test fun `all of a built-in scene's frames fit the decoded cache at the 80 dp widget`() {
        val widgetPx = 80 * 3.5f
        for (id in ids) {
            val scene = scene(id)
            val files = files(id)
            val thrown = scene.toss?.let { t -> listOfNotNull(t.thrown.clip, t.after?.clip).flatMap { scene.clips.getValue(it).frames } }.orEmpty().toSet()
            val bytes = scene.frames.indices.sumOf { f ->
                val (w, h) = ImageHeader.size(files.getValue(scene.frames[f]))!!
                val drawn = widgetPx * if (f in thrown) scene.toss!!.thrown.size else scene.box.size
                val scale = minOf(1f, drawn / maxOf(w, h))
                (w * scale).toLong() * (h * scale).toLong() * 4
            }
            assertTrue("$id: $bytes bytes decoded", bytes <= 8L * 1024 * 1024)
        }
    }
}
