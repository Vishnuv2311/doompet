package dev.vishnuv.realitycheck.blockscreen

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class BlockPhotosTest {
    private val dir: File = Files.createTempDirectory("block_photos").toFile()

    @Test fun capIs64MiB() {
        assertEquals(64L * 1024 * 1024, MAX_PHOTO_BYTES)
    }

    @Test fun copiesUpToTheCap() {
        val bytes = ByteArray(200_000) { it.toByte() }
        val out = File(dir, "sub/photo-1.jpg")
        copyCapped(ByteArrayInputStream(bytes), out, max = bytes.size.toLong())
        assertArrayEquals(bytes, out.readBytes())
    }

    @Test fun pastTheCapIsRefusedAndLeavesNoFile() {
        val out = File(dir, "photo-1.jpg")
        try {
            copyCapped(ByteArrayInputStream(ByteArray(200_001)), out, max = 200_000)
            fail("Expected PhotoTooLarge")
        } catch (_: PhotoTooLarge) {
        }
        assertFalse(out.exists())
    }

    // Refused while copying, before anything is decoded: neither the copy nor the JPEG is left behind
    @Test fun importRefusesATooLargePicture() {
        val out = File(dir, "photo-2.jpg")
        try {
            importPhoto(ByteArrayInputStream(ByteArray(1_025)), out, maxBytes = 1_024)
            fail("Expected PhotoTooLarge")
        } catch (_: PhotoTooLarge) {
        }
        assertFalse(out.exists())
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test fun sampleKeepsTheLongSideAtLeastTheCap() {
        assertEquals(1, importSampleSize(1600, 1200, 1600))
        assertEquals(1, importSampleSize(3199, 2000, 1600))
        assertEquals(2, importSampleSize(3200, 2400, 1600))
        assertEquals(4, importSampleSize(2400, 8000, 1600))
        assertEquals(1, importSampleSize(800, 600, 1600))
    }
}
