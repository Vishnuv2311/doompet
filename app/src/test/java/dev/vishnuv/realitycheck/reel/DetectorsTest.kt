package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
