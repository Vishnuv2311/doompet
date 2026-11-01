package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.png
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.zip
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.Stage
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Hostile and hand-made packs for schema 2. A pack comes from other people, so every input here must end in
// PackRead.Ok or PackRead.Rejected, never an exception.
class FramePackTest {
    private val manifest = PackManifest(schema = PackManifest.SCHEMA_FRAMES, id = "pack-1234abcd")

    private fun sceneBytes(scene: SceneFile = testScene()) =
        sceneJson.encodeToString(SceneFile.serializer(), scene).encodeToByteArray()

    private fun files(scene: SceneFile = testScene()): Map<String, ByteArray> =
        scene.frames.associateWith { webpVp8x(256, 256) } + ("scene.json" to sceneBytes(scene))

    private fun packBytes(m: PackManifest = manifest, f: Map<String, ByteArray> = files()) =
        ByteArrayOutputStream().also { PackWriter.write(m, f, it) }.toByteArray()

    private fun entries(m: PackManifest = manifest, f: Map<String, ByteArray> = files(), listed: Map<String, ByteArray> = f) =
        (listOf("manifest.json" to PackWriter.manifestBytes(m, listed)) + f.toList()).toTypedArray()

    private fun read(bytes: ByteArray, limits: PackLimits = PackLimits()) = PackReader.read(ByteArrayInputStream(bytes), limits)

    private fun rejected(bytes: ByteArray, limits: PackLimits = PackLimits()): String {
        val result = read(bytes, limits)
        assertTrue("expected rejection, got $result", result is PackRead.Rejected)
        return (result as PackRead.Rejected).reason
    }

    private fun named(n: Int) = testScene().copy(frames = (0 until n).map { "f%03d.webp".format(it) })

    @Test fun `a written frame pack reads back with its scene and every file`() {
        val pack = (read(packBytes()) as PackRead.Ok).pack
        assertEquals(testScene(), pack.scene)
        assertEquals(testScene().frames.toSet() + "scene.json", pack.files.keys)
        assertTrue(pack.manifest.isFrameScene)
    }

    @Test fun `the name comes from scene json, whatever the manifest says`() {
        val pack = (read(packBytes(manifest.copy(name = "Other"))) as PackRead.Ok).pack
        assertEquals("Test", pack.manifest.name)
    }

    @Test fun `entries in any order, stored uncompressed, read fine`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.setMethod(ZipOutputStream.STORED)
            for ((name, bytes) in entries().reversed()) {
                z.putNextEntry(ZipEntry(name).apply {
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                })
                z.write(bytes)
                z.closeEntry()
            }
        }
        assertTrue(read(out.toByteArray()) is PackRead.Ok)
    }

    @Test fun `a Mac zip's extra entry is refused by name`() {
        assertTrue(rejected(zip(*entries(), "__MACOSX/._f000.webp" to ByteArray(4))).contains("__MACOSX"))
    }

    @Test fun `a Tamil and emoji name round-trips`() {
        val pack = (read(packBytes(f = files(testScene().copy(name = "நாய் 🐶")))) as PackRead.Ok).pack
        assertEquals("நாய் 🐶", pack.manifest.name)
    }

    @Test fun `a byte order mark before scene json is fine`() {
        val marked = "﻿".encodeToByteArray() + sceneBytes()
        assertTrue(read(packBytes(f = files() + ("scene.json" to marked))) is PackRead.Ok)
    }

    @Test fun `300 frames read`() {
        assertTrue(read(packBytes(f = files(named(300)))) is PackRead.Ok)
    }

    @Test fun `301 frames don't`() {
        rejected(packBytes(f = files(named(301))))
    }

    @Test fun `rejects paths, directories and odd names`() {
        val webp = webpVp8x(256, 256)
        for (name in listOf("../f000.webp", "/f000.webp", "dir/f000.webp", "a\\b.webp", "F000.WEBP", "-x.webp", "f000.webp/")) {
            assertTrue(name, rejected(zip(*entries(), name to webp)).contains("bad entry name"))
        }
    }

    @Test fun `rejects a duplicate scene json`() {
        assertTrue(rejected(zip(*entries(), "scene.json" to sceneBytes())).contains("duplicate"))
    }

    @Test fun `rejects a duplicate frame`() {
        assertTrue(rejected(zip(*entries(), "f000.webp" to webpVp8x(256, 256))).contains("duplicate"))
    }

    @Test fun `rejects a pack with no scene json`() {
        assertTrue(rejected(packBytes(f = files() - "scene.json")).contains("scene.json"))
    }

    @Test fun `rejects a pack with no manifest`() {
        assertTrue(rejected(zip(*files().toList().toTypedArray())).contains("manifest"))
    }

    @Test fun `rejects a frame scene json doesn't name`() {
        assertTrue(rejected(packBytes(f = files() + ("zz.webp" to webpVp8x(256, 256)))).contains("scene.json"))
    }

    @Test fun `rejects a frame scene json names that isn't there`() {
        assertTrue(rejected(packBytes(f = files() - "f011.webp")).contains("scene.json"))
    }

    @Test fun `rejects a file the manifest doesn't list`() {
        assertTrue(rejected(zip(*entries(listed = files() - "f011.webp"))).contains("manifest"))
    }

    @Test fun `rejects a changed scene json`() {
        val changed = files() + ("scene.json" to sceneBytes(testScene().copy(name = "Changed")))
        assertTrue(rejected(zip(*entries(f = changed, listed = files()))).contains("scene.json"))
    }

    @Test fun `rejects a changed frame`() {
        val changed = files() + ("f000.webp" to webpVp8x(128, 128))
        assertTrue(rejected(zip(*entries(f = changed, listed = files()))).contains("f000.webp"))
    }

    @Test fun `rejects a file over the per-file cap`() {
        val big = webpVp8x(256, 256) + ByteArray(PackLimits().maxSceneFileBytes)
        assertTrue(rejected(packBytes(f = files() + ("f000.webp" to big))).contains("f000.webp"))
    }

    // Zeros deflate to almost nothing, and a zip's own size fields can lie: only what's inflated counts
    @Test fun `stops reading at an inflating bomb`() {
        val noise = Random(1).nextBytes(512 * 1024)
        val bytes = zip(*entries(), "bomb.webp" to ByteArray(PackLimits().maxEntryBytes + 1), "after.webp" to noise)
        var seen = 0L
        val counted = object : FilterInputStream(ByteArrayInputStream(bytes)) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, len).also { if (it > 0) seen += it }
        }
        val result = PackReader.read(counted as InputStream)
        assertTrue(result is PackRead.Rejected)
        assertTrue("read $seen of ${bytes.size}", seen < bytes.size / 2)
    }

    @Test fun `rejects a pack over the total cap, after reading`() {
        assertTrue(rejected(packBytes(), PackLimits(maxSceneBytes = 256)).contains("too large"))
    }

    @Test fun `rejects a pack over the total cap, while reading`() {
        assertTrue(rejected(packBytes(), PackLimits(maxTotalBytes = 256, maxSceneBytes = 256)).contains("too large"))
    }

    @Test fun `rejects too many entries`() {
        val many = (0 until 303).associate { "n$it.webp" to webpVp8x(8, 8) }
        assertTrue(rejected(packBytes(f = many)).contains("too many"))
    }

    @Test fun `rejects a PNG named webp`() {
        assertTrue(rejected(packBytes(f = files() + ("f000.webp" to png(256, 256)))).contains("f000.webp"))
    }

    @Test fun `rejects a frame larger than the side cap, by its header`() {
        assertTrue(rejected(packBytes(f = files() + ("f000.webp" to webpVp8x(4096, 256)))).contains("f000.webp"))
    }

    @Test fun `rejects text, truncated and zero-sized images`() {
        for (bytes in listOf("nope".toByteArray(), webpVp8x(256, 256).copyOf(20), webpVp8(0, 0))) {
            assertTrue(rejected(packBytes(f = files() + ("f000.webp" to bytes))).contains("f000.webp"))
        }
    }

    @Test fun `rejects an unknown schema`() {
        assertTrue(rejected(packBytes(manifest.copy(schema = 3))).contains("schema 3"))
    }

    @Test fun `rejects a newer renderer`() {
        rejected(packBytes(manifest.copy(minRenderer = 2)))
    }

    @Test fun `rejects a bad id`() {
        rejected(packBytes(manifest.copy(id = "../x")))
    }

    @Test fun `rejects scene format 2`() {
        assertTrue(rejected(packBytes(f = files(testScene().copy(format = 2)))).contains("format 2"))
    }

    @Test fun `rejects a scene with a broken reference`() {
        val broken = testScene().copy(stages = listOf(Stage(0f, "gone"), Stage(1f, "dead")))
        assertTrue(rejected(packBytes(f = files(broken))).contains("gone"))
    }

    @Test fun `rejects a blank name`() {
        assertTrue(rejected(packBytes(f = files(testScene().copy(name = "   ")))).contains("name"))
    }

    @Test fun `a rejection lists at most three of a scene's problems`() {
        val broken = testScene().copy(format = 2, stages = listOf(Stage(0.5f, "a"), Stage(0.2f, "b")))
        assertEquals(2, rejected(packBytes(f = files(broken))).count { it == ';' })
    }

    // The reason goes straight into a dialog, and laying out a megabyte of text freezes the app
    @Test fun `a huge frame name in scene json gives a short reason`() {
        val text = sceneBytes().decodeToString().replace("f000.webp", "a".repeat(900_000) + ".webp")
        assertTrue(rejected(packBytes(f = files() + ("scene.json" to text.toByteArray()))).length <= 400)
    }

    @Test fun `a huge entry name gives a short reason`() {
        assertTrue(rejected(zip(*entries(), "a".repeat(60_000) + ".webp" to webpVp8x(8, 8))).length <= 400)
    }

    @Test fun `rejects scene json that isn't json`() {
        rejected(packBytes(f = files() + ("scene.json" to "{".toByteArray())))
    }

    @Test fun `rejects scene json with wrong types`() {
        rejected(packBytes(f = files() + ("scene.json" to """{"format":"one"}""".toByteArray())))
    }

    @Test fun `rejects 1 MiB of nested brackets in an unknown field, without crashing`() {
        val nested = """{"format":1,"x":""" + "[".repeat(1024 * 1024 - 16)
        rejected(packBytes(f = files() + ("scene.json" to nested.toByteArray())))
    }

    @Test fun `rejects random bytes`() {
        rejected(Random(7).nextBytes(4096))
    }

    @Test fun `rejects an empty stream`() {
        rejected(ByteArray(0))
    }

    // Each frame a different width, and the zip in the opposite order to scene.json
    private fun widths(): Pack {
        val scene = testScene()
        val frames = scene.frames.withIndex().associate { (i, name) -> name to webpVp8x(100 + i, 256) }
        val files = (frames + ("scene.json" to sceneBytes(scene))).toList().reversed().toMap()
        return (read(packBytes(f = files)) as PackRead.Ok).pack
    }

    private fun width(bytes: ByteArray) = ImageHeader.size(bytes)!!.first

    @Test fun `a frame pack's previews come in frame order`() {
        val previews = previews(widths()) { width(it) }
        assertEquals((100 until 112).toList(), previews.images)
        assertEquals(null, previews.broken)
    }

    @Test fun `a frame that won't decode names itself and stops the import`() {
        val previews = previews(widths()) { bytes -> width(bytes).takeIf { it != 103 } }
        assertEquals("f003.webp", previews.broken)
    }

    @Test fun `a stage-still pack skips an image that won't decode, as before`() {
        val still = PackManifest(
            id = "pack-1234abcd",
            name = "My car",
            stages = listOf("intact.png", "final.png"),
            projectile = ProjectileSpec(image = "stone.png"),
            hitRegion = listOf(0.1f, 0.4f, 0.9f, 0.8f),
        )
        val files = mapOf("intact.png" to png(100, 100), "final.png" to png(101, 100), "stone.png" to png(102, 100))
        val previews = previews(Pack(still, files)) { bytes -> width(bytes).takeIf { it != 101 } }
        assertEquals(listOf(100, 102), previews.images)
        assertEquals(null, previews.broken)
    }

    @Test fun `rejects a truncated zip`() {
        val bytes = packBytes()
        rejected(bytes.copyOf(bytes.size / 2))
    }
}
