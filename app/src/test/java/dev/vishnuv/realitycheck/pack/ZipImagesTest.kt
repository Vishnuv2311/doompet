package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.png
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipImagesTest {
    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, bytes) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun read(bytes: ByteArray, limits: ZipImages.Limits = ZipImages.Limits()) = ZipImages.read(ByteArrayInputStream(bytes), limits)

    // Each picture a PNG of a different width, so its place in the result shows which entry it was
    private fun pic(w: Int) = png(w, 1)

    private fun widths(c: ZipContents) = c.images.map { java.nio.ByteBuffer.wrap(it, 16, 4).int }

    @Test fun `pictures come in name order, numbers as numbers`() {
        val c = read(zip("frame_10.png" to pic(10), "frame_2.png" to pic(2), "frame_1.png" to pic(1)))!!
        assertEquals(listOf(1, 2, 10), widths(c))
        assertNull(c.plan)
    }

    @Test fun `folders, Mac forks and hidden files are left out`() {
        val c = read(zip("art/" to ByteArray(0), "art/01.png" to pic(1), "__MACOSX/art/._01.png" to pic(9), "art/.DS_Store" to pic(8)))!!
        assertEquals(listOf(1), widths(c))
    }

    @Test fun `entries that aren't pictures are skipped`() {
        val c = read(zip("01.png" to pic(1), "notes.txt" to "hello".toByteArray(), "fake.png" to "not a png".toByteArray()))!!
        assertEquals(listOf(1), widths(c))
    }

    @Test fun `a json file is the plan, scene json first, a manifest never`() {
        assertEquals("{\"a\":1}", read(zip("01.png" to pic(1), "plan.json" to "{\"a\":1}".toByteArray()))!!.plan)
        assertEquals("S", read(zip("other.json" to "O".toByteArray(), "scene.json" to "S".toByteArray()))!!.plan)
        assertNull(read(zip("manifest.json" to "M".toByteArray())))
    }

    @Test fun `going over a cap or a broken zip reads as nothing, never a crash`() {
        assertNull(read(zip("01.png" to pic(1), "02.png" to pic(2)), ZipImages.Limits(maxImages = 1)))
        assertNull(read(zip("big.png" to pic(1) + ByteArray(5000)), ZipImages.Limits(maxImageBytes = 1000)))
        assertNull(read(zip("01.png" to pic(1), "02.png" to pic(2)), ZipImages.Limits(maxEntries = 1)))
        assertNull(read("PK\u0003\u0004 not really".toByteArray()))
    }

    // Every picture is held in memory until the zip is read, so the total must stay well under a phone's heap
    // (256 MiB on a Pixel 8). A zip bomb of PNG-looking zeros under the old 256 MiB total ran the app out of memory.
    @Test fun `the pictures together stay well under a phone's heap`() {
        assertTrue(ZipImages.Limits().maxTotalBytes <= 96L * 1024 * 1024)
        val two = zip("01.png" to pic(1) + ByteArray(3000), "02.png" to pic(2) + ByteArray(3000))
        assertNull(read(two, ZipImages.Limits(maxTotalBytes = 5000)))
    }

    @Test fun `running out of memory reads as nothing, never a crash`() {
        val starved = object : java.io.InputStream() {
            override fun read(): Int = throw OutOfMemoryError("test")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw OutOfMemoryError("test")
        }
        assertNull(ZipImages.read(starved))
    }

    @Test fun `a zip is told from a picture by its first bytes`() {
        assertTrue(ZipImages.isZip(zip("01.png" to pic(1))))
        assertFalse(ZipImages.isZip(pic(1)))
        assertFalse(ZipImages.isZip(ByteArray(2)))
    }

    @Test fun naturalOrder() {
        val names = listOf("Frame10.png", "frame9.png", "frame009b.png", "a.png", "frame1.png")
        assertEquals(listOf("a.png", "frame1.png", "frame9.png", "frame009b.png", "Frame10.png"), names.sortedWith(ZipImages::naturalCompare))
    }
}
