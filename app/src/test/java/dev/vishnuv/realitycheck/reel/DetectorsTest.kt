package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorsTest {
    private fun instagram(dump: String) = InstagramDetector.fingerprint(DumpNode.load(dump), DumpNode.PHONE)
    private fun youtube(dump: String) = YouTubeShortsDetector.fingerprint(DumpNode.load(dump), DumpNode.PHONE)

    @Test fun `instagram reel is identified`() {
        assertNotNull(instagram("instagram_reel_1"))
    }

    @Test fun `different instagram reels get different fingerprints`() {
        assertNotEquals(instagram("instagram_reel_1"), instagram("instagram_reel_2"))
    }

    @Test fun `opening comments keeps the instagram reel's fingerprint`() {
        assertEquals(instagram("instagram_reel_2"), instagram("instagram_reel_comments"))
    }

    @Test fun `youtube short is identified`() {
        assertNotNull(youtube("youtube_shorts_1"))
    }

    @Test fun `different youtube shorts get different fingerprints`() {
        assertNotEquals(youtube("youtube_shorts_1"), youtube("youtube_shorts_2"))
    }

    @Test fun `youtube home is not a short`() {
        assertNull(youtube("youtube_home"))
    }

    @Test fun `youtube comments panel hides the short, so nothing is counted`() {
        assertNull(youtube("youtube_shorts_comments"))
    }

    @Test fun `detectors ignore other apps' screens`() {
        assertNull(instagram("youtube_shorts_1"))
        assertNull(youtube("instagram_reel_1"))
    }

    @Test fun `detectors are looked up by package`() {
        assertEquals(InstagramDetector, Detectors.forPackage("com.instagram.android"))
        assertEquals(YouTubeShortsDetector, Detectors.forPackage("com.google.android.youtube"))
        assertNull(Detectors.forPackage("com.example.notes"))
    }
}
