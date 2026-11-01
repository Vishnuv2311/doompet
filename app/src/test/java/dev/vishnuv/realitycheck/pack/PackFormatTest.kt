package dev.vishnuv.realitycheck.pack

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackFormatTest {
    private val manifest = PackManifest(
        id = "pack-1234abcd",
        name = "My car",
        stages = listOf("intact.png", "final.png"),
        projectile = ProjectileSpec(image = "stone.png"),
        decal = "crack.png",
        hitRegion = listOf(0.1f, 0.4f, 0.9f, 0.8f),
    )
    private val files = mapOf(
        "intact.png" to png(512, 512),
        "final.png" to png(512, 512),
        "stone.png" to png(128, 128),
        "crack.png" to png(128, 128),
    )

    private fun packBytes(m: PackManifest = manifest, f: Map<String, ByteArray> = files) =
        ByteArrayOutputStream().also { PackWriter.write(m, f, it) }.toByteArray()

    private fun read(bytes: ByteArray) = PackReader.read(ByteArrayInputStream(bytes))

    private fun rejected(bytes: ByteArray): String {
        val result = read(bytes)
        assertTrue("expected rejection, got $result", result is PackRead.Rejected)
        return (result as PackRead.Rejected).reason
    }

    @Test fun `a written pack reads back with the same manifest and files`() {
        val pack = (read(packBytes()) as PackRead.Ok).pack
        assertEquals(manifest.copy(files = pack.manifest.files), pack.manifest)
        files.forEach { (name, bytes) -> assertArrayEquals(bytes, pack.files[name]) }
    }

    @Test fun `every file is hashed in the manifest`() {
        val pack = (read(packBytes()) as PackRead.Ok).pack
        assertEquals(files.keys, pack.manifest.files.keys)
    }

    @Test fun `rejects path traversal`() {
        rejected(zip("manifest.json" to "{}".toByteArray(), "../evil.png" to png(8, 8)))
    }

    @Test fun `rejects directories and nested paths`() {
        rejected(zip("manifest.json" to "{}".toByteArray(), "dir/a.png" to png(8, 8)))
    }

    @Test fun `rejects duplicate entries`() {
        val m = PackWriter.manifestBytes(manifest, files)
        rejected(zip("manifest.json" to m, "intact.png" to png(8, 8), "intact.png" to png(8, 8)))
    }

    @Test fun `rejects a file the manifest doesn't list`() {
        rejected(zipWithManifest(files + ("extra.png" to png(8, 8)), manifestFiles = files))
    }

    @Test fun `rejects a missing file`() {
        rejected(zipWithManifest(files - "final.png", manifestFiles = files))
    }

    @Test fun `rejects a file whose hash doesn't match`() {
        val tampered = files + ("final.png" to png(256, 256))
        rejected(zipWithManifest(tampered, manifestFiles = files))
    }

    @Test fun `rejects an oversized entry while streaming`() {
        val huge = png(64, 64) + ByteArray(PackLimits().maxEntryBytes + 1)
        rejected(packBytes(f = files + ("intact.png" to huge)))
    }

    @Test fun `rejects too many entries`() {
        val many = (0 until 20).associate { "s$it.png" to png(8, 8) }
        rejected(packBytes(manifest.copy(stages = many.keys.toList().take(5)), files + many))
    }

    @Test fun `rejects images larger than the cap, judged by header`() {
        assertTrue(rejected(packBytes(f = files + ("intact.png" to png(4096, 512)))).contains("intact.png"))
    }

    @Test fun `rejects bytes that aren't an image`() {
        rejected(packBytes(f = files + ("intact.png" to "not an image".toByteArray())))
    }

    @Test fun `rejects an unsupported schema`() {
        rejected(packBytes(manifest.copy(schema = 3)))
    }

    @Test fun `rejects an unknown template`() {
        rejected(packBytes(manifest.copy(template = "TELEPORT")))
    }

    @Test fun `rejects a hit region outside the image`() {
        rejected(packBytes(manifest.copy(hitRegion = listOf(0.5f, 0.4f, 1.5f, 0.8f))))
        rejected(packBytes(manifest.copy(hitRegion = listOf(0.8f, 0.4f, 0.2f, 0.8f))))
    }

    @Test fun `needs two to five stages`() {
        rejected(packBytes(manifest.copy(stages = listOf("intact.png"))))
    }

    @Test fun `a stage's extra frame and the life preset round-trip`() {
        val m = manifest.copy(life = "CREATURE", alts = mapOf("intact.png" to "intact_alt.png"))
        val pack = (read(packBytes(m, files + ("intact_alt.png" to png(512, 512)))) as PackRead.Ok).pack
        assertEquals("CREATURE", pack.manifest.life)
        assertEquals(mapOf("intact.png" to "intact_alt.png"), pack.manifest.alts)
    }

    @Test fun `an extra frame must belong to a stage`() {
        rejected(packBytes(manifest.copy(alts = mapOf("stone.png" to "x_alt.png")), files + ("x_alt.png" to png(64, 64))))
    }

    @Test fun `an extra frame must be in the pack`() {
        rejected(zipWithManifest(files, manifestFiles = files, m = manifest.copy(alts = mapOf("intact.png" to "gone.png"))))
    }

    @Test fun `rejects an unknown life preset`() {
        rejected(packBytes(manifest.copy(life = "DANCING")))
    }

    @Test fun `rejects a missing manifest`() {
        rejected(zip("intact.png" to png(8, 8)))
    }

    @Test fun `reads webp sizes from all three header kinds`() {
        assertEquals(300 to 200, ImageHeader.size(webpVp8x(300, 200)))
        assertEquals(300 to 200, ImageHeader.size(webpVp8l(300, 200)))
        assertEquals(300 to 200, ImageHeader.size(webpVp8(300, 200)))
        assertEquals(64 to 32, ImageHeader.size(png(64, 32)))
    }

    private fun zipWithManifest(f: Map<String, ByteArray>, manifestFiles: Map<String, ByteArray>, m: PackManifest = manifest) =
        zip(*(listOf("manifest.json" to PackWriter.manifestBytes(m, manifestFiles)) + f.toList()).toTypedArray())

    companion object {
        fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
            val out = ByteArrayOutputStream()
            // ZipOutputStream refuses duplicate names, so duplicates are written by hand-built streams below
            val seen = HashSet<String>()
            ZipOutputStream(out).use { z ->
                for ((name, bytes) in entries) {
                    if (!seen.add(name)) return duplicateZip(entries)
                    z.putNextEntry(ZipEntry(name))
                    z.write(bytes)
                    z.closeEntry()
                }
            }
            return out.toByteArray()
        }

        // A second archive appended after the first one's local entries: ZipInputStream reads local entries
        // in order and never sees a central directory, so it meets the same name twice
        fun duplicateZip(entries: Array<out Pair<String, ByteArray>>): ByteArray {
            val first = entries.toList().distinctBy { it.first }
            val rest = entries.toList().drop(first.size)
            return localEntries(archive(first)) + archive(rest)
        }

        fun archive(entries: List<Pair<String, ByteArray>>): ByteArray =
            ByteArrayOutputStream().also { o ->
                ZipOutputStream(o).use { z -> entries.forEach { z.putNextEntry(ZipEntry(it.first)); z.write(it.second); z.closeEntry() } }
            }.toByteArray()

        // Everything before the central directory (signature PK\u0001\u0002)
        fun localEntries(bytes: ByteArray): ByteArray {
            for (i in 0 until bytes.size - 3) {
                if (bytes[i] == 0x50.toByte() && bytes[i + 1] == 0x4b.toByte() && bytes[i + 2] == 0x01.toByte() && bytes[i + 3] == 0x02.toByte()) {
                    return bytes.copyOf(i)
                }
            }
            return bytes
        }

        // Signature and IHDR only: enough for header checks, which never decode pixels
        fun png(w: Int, h: Int): ByteArray = ByteBuffer.allocate(8 + 25)
            .put(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
            .putInt(13).put("IHDR".toByteArray()).putInt(w).putInt(h)
            .put(byteArrayOf(8, 6, 0, 0, 0)).putInt(0)
            .array()

        private fun riff(chunk: String, payload: ByteArray): ByteArray =
            "RIFF".toByteArray() + le32(4 + 8 + payload.size) + "WEBP".toByteArray() + chunk.toByteArray() + le32(payload.size) + payload

        fun webpVp8x(w: Int, h: Int) = riff("VP8X", ByteArray(4) + le24(w - 1) + le24(h - 1))

        fun webpVp8l(w: Int, h: Int): ByteArray {
            val bits = (w - 1) or ((h - 1) shl 14)
            return riff("VP8L", byteArrayOf(0x2f) + le32(bits))
        }

        fun webpVp8(w: Int, h: Int) =
            riff("VP8 ", byteArrayOf(0, 0, 0, 0x9d.toByte(), 0x01, 0x2a) + le16(w) + le16(h))

        private fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
        private fun le24(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte())
        private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    }
}
