package dev.vishnuv.realitycheck.pack

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackFormatTest {
    private fun read(bytes: ByteArray) = PackReader.read(ByteArrayInputStream(bytes))

    private fun rejected(bytes: ByteArray): String {
        val result = read(bytes)
        assertTrue("expected rejection, got $result", result is PackRead.Rejected)
        return (result as PackRead.Rejected).reason
    }

    // A complete pack from an older build, written by hand since the app can no longer describe one
    @Test fun `rejects schema 1`() {
        val image = png(512, 512)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(image).joinToString("") { "%02x".format(it) }
        val old = """{"format":"doompet","schema":1,"minRenderer":1,"id":"pack-1234abcd","name":"My car","revision":1,"template":"THROW_ARC",
            "stages":["intact.png","final.png"],"projectile":{"image":"stone.png"},"hitRegion":[0.1,0.4,0.9,0.8],"life":"OBJECT",
            "files":{"intact.png":"$hash","final.png":"$hash","stone.png":"$hash"}}"""
        val reason = rejected(zip("manifest.json" to old.toByteArray(), "intact.png" to image, "final.png" to image, "stone.png" to image))
        assertEquals("unsupported schema 1", reason)
        val problem = (read(zip("manifest.json" to old.toByteArray(), "intact.png" to image, "final.png" to image, "stone.png" to image)) as PackRead.Rejected).problem
        assertEquals(PackProblem.OLDER, problem)
    }

    // People see words for the problem, never the reason; a broken zip is damaged, not a crash
    @Test fun `a broken zip is damaged`() {
        val result = read("not a zip at all".toByteArray())
        assertEquals(PackProblem.DAMAGED, (result as PackRead.Rejected).problem)
    }

    @Test fun `rejects path traversal`() {
        rejected(zip("manifest.json" to "{}".toByteArray(), "../evil.png" to png(8, 8)))
    }

    @Test fun `rejects directories and nested paths`() {
        rejected(zip("manifest.json" to "{}".toByteArray(), "dir/a.png" to png(8, 8)))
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
