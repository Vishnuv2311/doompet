package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorsTest {
    private fun instagram(dump: String) = InstagramDetector.read(DumpNode.load(dump), DumpNode.PHONE)
    private fun youtube(dump: String) = YouTubeShortsDetector.read(DumpNode.load(dump), DumpNode.PHONE)
    private fun snapchat(dump: String) = SnapchatSpotlightDetector.read(DumpNode.load(dump), DumpNode.PHONE)

    @Test fun `instagram reel is identified`() {
        assertNotNull(instagram("instagram_reel_1")?.fingerprint)
    }

    @Test fun `different instagram reels get different fingerprints`() {
        assertNotEquals(instagram("instagram_reel_1"), instagram("instagram_reel_2"))
    }

    @Test fun `opening comments keeps the instagram reel's fingerprint`() {
        assertEquals(instagram("instagram_reel_2"), instagram("instagram_reel_comments"))
    }

    @Test fun `youtube short is identified`() {
        assertNotNull(youtube("youtube_shorts_1")?.fingerprint)
    }

    @Test fun `different youtube shorts get different fingerprints`() {
        assertNotEquals(youtube("youtube_shorts_1"), youtube("youtube_shorts_2"))
    }

    @Test fun `youtube home is not the shorts player`() {
        assertNull(youtube("youtube_home"))
    }

    @Test fun `youtube comments panel hides the short, so nothing is counted, but the player is still on screen`() {
        assertEquals(ReelScreen(null), youtube("youtube_shorts_comments"))
    }

    @Test fun `snapchat spotlight snap is identified by its page only`() {
        val fingerprint = snapchat("snapchat_spotlight_1")?.fingerprint
        // Creator then song; the tab bar, the counters and the survey card on this snap are left out
        assertEquals("Test Author|Contains: Test Author (Jhankar) - Alka Yagnik, Kumar Sanu and P. Sunanda", fingerprint)
    }

    @Test fun `different snapchat snaps get different fingerprints`() {
        assertNotEquals(snapchat("snapchat_spotlight_1"), snapchat("snapchat_spotlight_2"))
        assertNotNull(snapchat("snapchat_spotlight_2")?.fingerprint)
    }

    @Test fun `the snapchat survey and changing counters keep the fingerprint`() {
        fun spotlight(vararg pageTexts: String, survey: Boolean = false): ReelNode {
            val surveyNode = FakeNode(
                viewId = "com.snapchat.android:id/spotlight_cta_survey",
                children = listOf(FakeNode(text = "Is this video relevant to you?"), FakeNode(text = "Yes"), FakeNode(text = "No")),
            )
            val page = FakeNode(description = "opera_content_index:", children = pageTexts.map { FakeNode(text = it) } + listOfNotNull(surveyNode.takeIf { survey }))
            // A neighbouring page the pager keeps, off screen
            val next = FakeNode(description = "opera_content_index:", bounds = Box(0, 2400, 1080, 4800), children = listOf(FakeNode(text = "Next")))
            val viewer = FakeNode(viewId = "com.snapchat.android:id/opera_viewer", children = listOf(page, next))
            return FakeNode(viewId = "com.snapchat.android:id/spotlight_container", children = listOf(viewer, FakeNode(text = "Chat")))
        }
        val before = SnapchatSpotlightDetector.read(spotlight("Bob", "Contains: Song", "12.3K"), DumpNode.PHONE)
        val after = SnapchatSpotlightDetector.read(spotlight("Bob", "Contains: Song", "12.4K", survey = true), DumpNode.PHONE)
        assertEquals(ReelScreen("Bob|Contains: Song"), before)
        assertEquals(before, after)
    }

    // The reel apps in Spanish and Hindi: no label is listed for them, and they are still counted
    private val spanish: (String) -> String = {
        it.replace("Reel by ", "Reel de ").replace("Double tap to play or pause.", "Toca dos veces para reproducir o pausar.")
            .replace("Go to channel ", "Ir al canal ").replace("Subscribe to ", "Suscribirse a ")
    }
    private val hindi: (String) -> String = {
        it.replace(Regex("Go to channel (@[^\"]+)"), "$1 चैनल पर जाएं").replace("Reel by ", "रील: ")
    }

    @Test fun `instagram in another language is identified, and told apart`() {
        val one = InstagramDetector.read(DumpNode.load("instagram_reel_1", spanish), DumpNode.PHONE)
        val two = InstagramDetector.read(DumpNode.load("instagram_reel_2", spanish), DumpNode.PHONE)
        assertNotNull(one?.fingerprint)
        assertNotEquals(one, two)
        assertEquals(two, InstagramDetector.read(DumpNode.load("instagram_reel_comments", spanish), DumpNode.PHONE))
        assertNotNull(InstagramDetector.read(DumpNode.load("instagram_reel_1", hindi), DumpNode.PHONE)?.fingerprint)
    }

    @Test fun `youtube in another language is identified by the channel handle`() {
        for (language in listOf(spanish, hindi)) {
            val one = YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_1", language), DumpNode.PHONE)
            val two = YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_2", language), DumpNode.PHONE)
            assertNotNull(one?.fingerprint)
            assertNotEquals(one, two)
            assertTrue(one!!.fingerprint!!.startsWith("@"))
        }
    }

    @Test fun `youtube comments in another language still count nothing`() {
        assertEquals(ReelScreen(null), YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_comments", spanish), DumpNode.PHONE))
    }

    @Test fun `an unlisted language reads the same reel as english would, apart from the label`() {
        assertEquals("Reel by bob", reelAuthor("Reel by bob. Double tap to play or pause.", listOf("Reel by ")))
        assertEquals("Reel de bob", reelAuthor("Reel de bob. Toca dos veces.", listOf("Reel by ")))
        assertNull(reelAuthor("Loading", listOf("Reel by ")))
        assertEquals("@bob", channelHandle("Ir al canal @bob"))
        assertNull(channelHandle("@commenter"))
    }

    @Test fun `detectors tell their reel viewer from other screens`() {
        assertNull(instagram("youtube_shorts_1"))
        assertNull(youtube("instagram_reel_1"))
        assertNull(snapchat("youtube_shorts_1"))
        assertNull(instagram("snapchat_spotlight_1"))
    }

    @Test fun `reel apps are known by package`() {
        assertEquals(InstagramDetector, Detectors.forPackage("com.instagram.android"))
        assertEquals(YouTubeShortsDetector, Detectors.forPackage("com.google.android.youtube"))
        assertEquals(SnapchatSpotlightDetector, Detectors.forPackage("com.snapchat.android"))
        assertNull(Detectors.forPackage("com.example.notes"))
    }
}

// A hand-made node, full screen unless told otherwise
private class FakeNode(
    override val viewId: String? = null,
    override val text: String? = null,
    override val description: String? = null,
    override val bounds: Box = DumpNode.PHONE,
    private val children: List<FakeNode> = emptyList(),
) : ReelNode {
    override val childCount: Int get() = children.size
    override fun child(index: Int): ReelNode = children[index]
    override fun findByViewId(id: String): List<ReelNode> =
        (listOf(this).filter { it.viewId == id } + children.flatMap { it.findByViewId(id) })
}
