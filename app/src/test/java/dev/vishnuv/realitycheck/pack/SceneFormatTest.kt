package dev.vishnuv.realitycheck.pack

import com.networknt.schema.InputFormat
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

// docs/scene-format is the format's one definition: its schema and PackReader must agree on every example.
// A schema can't check references, so the examples in broken/references only the reader refuses.
class SceneFormatTest {
    private val root = File("../docs/scene-format")
    private val labScenes = File("src/labScenes/assets/scenes")
    private val builtInScenes = File("src/main/assets/builtin")

    // The scenes this repo bundles: the built-in ones and any test scenes
    private val bundled get() = listOf(builtInScenes, labScenes).flatMap { it.listFiles().orEmpty().filter(File::isDirectory) }
    private val manifest = PackManifest(schema = PackManifest.SCHEMA_FRAMES, id = "pack-1234abcd")
    private val schema by lazy {
        JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(File(root, "scene.schema.json").readText())
    }
    private val expected: Map<String, String> by lazy {
        Json.decodeFromString(File(root, "examples/broken/expected.json").readText())
    }

    private fun examples(dir: String): List<File> {
        val files = File(root, "examples/$dir").listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
        assertTrue("no examples in $dir", files.isNotEmpty())
        return files
    }

    private fun schemaErrors(text: String) = schema.validate(text, InputFormat.JSON)

    private fun pack(files: Map<String, ByteArray>) =
        ByteArrayOutputStream().also { PackWriter.write(manifest, files, it) }.toByteArray()

    // A stand-in picture for each name in the example's frames that a pack may hold
    private fun exampleFiles(text: String): Map<String, ByteArray> {
        val frames = runCatching {
            Json.parseToJsonElement(text).jsonObject.getValue("frames").jsonArray.map { it.jsonPrimitive.content }
        }.getOrDefault(emptyList())
        return frames.filter(FILE_NAME::matches).associateWith { webpVp8x(256, 256) } + (SCENE_FILE to text.encodeToByteArray())
    }

    private fun read(bytes: ByteArray) = PackReader.read(ByteArrayInputStream(bytes))

    private fun assertRefused(example: File) {
        val result = read(pack(exampleFiles(example.readText())))
        assertTrue("${example.name}: $result", result is PackRead.Rejected)
        val reason = (result as PackRead.Rejected).reason
        val piece = expected.getValue(example.name)
        assertTrue("${example.name}: \"$reason\" should contain \"$piece\"", reason.contains(piece))
    }

    @Test fun `every valid example passes the schema and reads as a pack`() {
        for (example in examples("valid")) {
            val text = example.readText()
            assertEquals(example.name, emptySet<Any>(), schemaErrors(text))
            val result = read(pack(exampleFiles(text)))
            assertTrue("${example.name}: $result", result is PackRead.Ok)
        }
    }

    @Test fun `every shape example fails the schema and the reader, with the expected reason`() {
        for (example in examples("broken/shape")) {
            assertFalse(example.name, schemaErrors(example.readText()).isEmpty())
            assertRefused(example)
        }
    }

    @Test fun `every reference example passes the schema and fails the reader, with the expected reason`() {
        for (example in examples("broken/references")) {
            assertEquals(example.name, emptySet<Any>(), schemaErrors(example.readText()))
            assertRefused(example)
        }
    }

    @Test fun `every broken example has an expected reason, and none is left over`() {
        val names = (examples("broken/shape") + examples("broken/references")).map { it.name }.toSet()
        assertEquals(names, expected.keys)
    }

    @Test fun `the reference's own examples are valid`() {
        val blocks = Regex("```json\\n(.*?)```", RegexOption.DOT_MATCHES_ALL).findAll(File(root, "README.md").readText()).map { it.groupValues[1] }.toList()
        assertEquals(2, blocks.size)
        val listed = Json.parseToJsonElement(blocks[0]).jsonObject
        assertEquals(PackManifest.SCHEMA_FRAMES, listed.getValue("schema").jsonPrimitive.content.toInt())
        assertEquals(emptySet<Any>(), schemaErrors(blocks[1]))
        val result = read(pack(exampleFiles(blocks[1])))
        assertTrue("$result", result is PackRead.Ok)
    }

    @Test fun `every bundled scene passes the schema`() {
        assertTrue(bundled.isNotEmpty())
        for (dir in bundled) {
            assertEquals(dir.name, emptySet<Any>(), schemaErrors(File(dir, "scene.json").readText()))
        }
    }

    @Test fun `every bundled scene reads as a pack under the caps, with its real frames`() {
        assertTrue(bundled.isNotEmpty())
        for (dir in bundled) {
            val text = File(dir, "scene.json").readText()
            val names = exampleFiles(text).keys
            val result = read(pack(names.associateWith { File(dir, it).readBytes() }))
            assertTrue("${dir.name}: $result", result is PackRead.Ok)
        }
    }

    // functions/src/test/scenePack.test.ts holds the server's pack writer to this same file
    @Test fun `a pack the server made reads as a pack`() {
        val pack = (PackReader.read(File(root, "examples/server-made.doompet").inputStream()) as PackRead.Ok).pack
        assertEquals(PackManifest.SCHEMA_FRAMES, pack.manifest.schema)
        assertTrue(pack.scene!!.frames.all { it in pack.files })
    }

    private fun packTool(vararg args: String): Int {
        val available = runCatching { ProcessBuilder("python3", "--version").start().waitFor() == 0 }.getOrDefault(false)
        assumeTrue("python3 isn't installed", available)
        return ProcessBuilder(listOf("python3", "../tools/frames/pack.py") + args).redirectErrorStream(true).start().let {
            it.inputStream.readBytes()
            it.waitFor()
        }
    }

    @Test fun `pack py makes a pack the reader accepts`() {
        val out = File(Files.createTempDirectory("pack").toFile(), "wet_cat.doompet")
        assertEquals(0, packTool(File(builtInScenes, "wet_cat").path, out.path))
        val pack = (PackReader.read(out.inputStream()) as PackRead.Ok).pack
        assertEquals(PackManifest.SCHEMA_FRAMES, pack.manifest.schema)
        assertTrue(pack.scene!!.frames.all { it in pack.files })
    }

    @Test fun `pack py refuses a scene with a frame missing`() {
        val dir = Files.createTempDirectory("scene").toFile()
        File(builtInScenes, "wet_cat/scene.json").copyTo(File(dir, "scene.json"))
        val out = File(dir, "out.doompet")
        assertTrue(packTool(dir.path, out.path) != 0)
        assertFalse(out.exists())
    }
}
