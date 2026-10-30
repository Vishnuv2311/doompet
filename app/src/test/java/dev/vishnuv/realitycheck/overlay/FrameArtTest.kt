package dev.vishnuv.realitycheck.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameArtTest {
    // A frame that can't be decoded is skipped (drawn as nothing), never a crash in the overlay's onDraw;
    // it is tried once, not on every frame
    @Test fun `an undecodable frame is skipped, not a crash`() {
        var tries = 0
        val art = FrameArt(arrayOf(byteArrayOf(1, 2, 3))) { _, _ -> tries++; error("Undecodable image") }
        assertNull(art.bitmap(0, 64))
        assertNull(art.bitmap(0, 64))
        assertEquals(1, tries)
    }
}
