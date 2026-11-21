package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorsTest {
    private fun instagram(dump: String) = InstagramDetector.read(DumpNode.load(dump), DumpNode.PHONE)
    private fun youtube(dump: String) = YouTubeShortsDetector.read(DumpNode.load(dump), DumpNode.PHONE)
    private fun snapchat(dump: String) = SnapchatSpotlightDetector.read(DumpNode.load(dump), DumpNode.PHONE)
    private fun facebook(dump: String, rewrite: (String) -> String = { it }) =
        FacebookReelsDetector.read(DumpNode.load(dump, rewrite), DumpNode.PHONE)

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

    @Test fun `youtube 21_45 shorts, with no overlay root, are identified`() {
        val one = youtube("youtube_shorts_v21_1")?.fingerprint
        assertNotNull(one)
        assertNotEquals(one, youtube("youtube_shorts_v21_2")?.fingerprint)
    }

    @Test fun `a short with no time bar keeps the same channel and caption identity`() {
        val landing = DumpNode.load("youtube_shorts_v21_1") { it.replace(Regex("""content-desc="\d+ minutes? [^"]* of [^"]*""""), "content-desc=\"\"") }
        assertEquals(youtube("youtube_shorts_v21_1"), YouTubeShortsDetector.read(landing, DumpNode.PHONE))
    }

    @Test fun `youtube 21_45 ad is on the player but not counted`() {
        assertEquals(ReelScreen(null), youtube("youtube_shorts_v21_ad"))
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
        assertEquals("Gnpwvmlrtrg|Contains: Cvkhcxh Cxoaiu Qjkm Wsvqnvm (Amysmol) - Mavj Mgqqus, Gtsez Bnqj zpg L. Koxqwda", fingerprint)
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

    @Test fun `instagram mid-swipe isn't read, so one reel can't get two fingerprints`() {
        val ig = "com.instagram.android:id/"
        val pagerBox = Box(0, 132, 1080, 2211)
        // Reel A's page above, reel B's below, split at y. Each caption sits 63 px above its page's bottom, and the
        // pager clips what's outside it, as Android reports bounds.
        fun reels(y: Int): ReelNode {
            fun page(author: String, caption: String, top: Int): FakeNode {
                val box = Box(0, top, 1080, top + 2079)
                return FakeNode(
                    bounds = box.intersect(pagerBox),
                    children = listOf(
                        FakeNode(viewId = ig + "clips_video_container", description = "Reel by $author. Double tap to play or pause.", bounds = box.intersect(pagerBox)),
                        FakeNode(viewId = ig + "clips_caption_component", text = caption, bounds = Box(42, top + 1953, 943, top + 2016).intersect(pagerBox)),
                    ),
                )
            }
            val a = page("anna", "caption A", y - 2079)
            val b = page("bob", "caption B", y)
            return FakeNode(viewId = ig + "clips_viewer_view_pager", bounds = pagerBox, children = listOf(a, b))
        }
        fun read(y: Int) = InstagramDetector.read(reels(y), DumpNode.PHONE)
        val settled = read(132)
        assertEquals("Reel by bob|caption B", settled?.fingerprint)
        // Halfway, and with a tenth of A left: on the viewer, but no fingerprint (it could mix "bob" and "caption A")
        assertEquals(ReelScreen(null, swiping = true), read(1100))
        assertEquals(ReelScreen(null, swiping = true), read(340))
        // A sliver under 2%: the same reel as settled, so it counts once
        assertEquals(settled, read(160))
    }

    @Test fun `one page alone is settled, however small its player`() {
        val pager = Box(0, 132, 1080, 2211)
        assertTrue(onePageShown(listOf(pager), pager))
        // The comments sheet shrinks the player
        assertTrue(onePageShown(listOf(Box(222, 132, 858, 1180)), pager))
        // Neighbours kept off screen don't count
        assertTrue(onePageShown(listOf(pager, Box(0, 2211, 1080, 4290), Box(0, -1947, 1080, 132)), pager))
        assertFalse(onePageShown(listOf(Box(0, 132, 1080, 1100), Box(0, 1100, 1080, 2211)), pager))
        assertFalse(onePageShown(listOf(Box(0, 132, 1080, 340), Box(0, 340, 1080, 2211)), pager))
        // 5% of the old page: its caption can still show
        assertFalse(onePageShown(listOf(Box(0, 132, 1080, 236), Box(0, 236, 1080, 2211)), pager))
        assertTrue(onePageShown(listOf(Box(0, 132, 1080, 160), Box(0, 160, 1080, 2211)), pager))
    }

    @Test fun `facebook reel is identified by its author and caption`() {
        // The caption is whole, from the viewer's description, not the line cut at "... more"
        val fingerprint = facebook("facebook_reel_1")?.fingerprint!!
        assertTrue(fingerprint.startsWith("Xdwoce RJT Qrlel|✅EkjsParn👉 kpaey://cqe.hkbbzi.lli/rlihw.hkbbzi?z=aeNLuLg3M0lJTv09z"))
        assertTrue(fingerprint.endsWith("#mnjghjmysftdbiw100"))
        // Counters and the Follow button are left out
        assertTrue("reactions" !in fingerprint && "Follow" !in fingerprint)
    }

    @Test fun `different facebook reels get different fingerprints`() {
        assertNotNull(facebook("facebook_reel_2")?.fingerprint)
        assertNotEquals(facebook("facebook_reel_1"), facebook("facebook_reel_2"))
    }

    @Test fun `a facebook reel opened from the feed is identified too`() {
        assertEquals("Vzfi Dwzvkek Penwu", facebook("facebook_feed_reel_1")?.fingerprint?.substringBefore('|'))
        assertNotEquals(facebook("facebook_feed_reel_1"), facebook("facebook_feed_reel_2"))
        assertNotNull(facebook("facebook_feed_reel_2")?.fingerprint)
    }

    @Test fun `facebook counters and the follow button changing keep the fingerprint`() {
        val later = facebook("facebook_reel_1") {
            it.replace("95 reactions", "96 reactions").replace("3 comments", "4 comments").replace("Follow Xdwoce RJT Qrlel", "Following")
        }
        assertEquals(facebook("facebook_reel_1"), later)
    }

    @Test fun `facebook home, its feed reels and the comments sheet are not the reel viewer`() {
        // The home tab keeps the reels page in the tree at zero width, and plays reels inline in the feed
        assertNull(facebook("facebook_home"))
        assertNull(facebook("facebook_comments"))
        // A friend-suggestion card in the reels tab: no reel on screen
        assertNull(facebook("facebook_suggestions"))
    }

    // Facebook 588 (Nov 2026, a Pixel 8 in English) labels its viewer just "Reel": found by its shape and author button
    @Test fun `facebook 588 reels are identified without a viewer label`() {
        val one = facebook("facebook_588_reel_1")?.fingerprint!!
        assertTrue(one.startsWith("QL OERC|Oerc nzeqt"))
        assertNotNull(facebook("facebook_588_reel_2")?.fingerprint)
        assertNotEquals(facebook("facebook_588_reel_1"), facebook("facebook_588_reel_2"))
        // In other languages the label is unknown too: only the shape and the author's button count
        assertEquals(facebook("facebook_588_reel_1"), facebook("facebook_588_reel_1") { it.replace("content-desc=\"Reel\"", "content-desc=\"Рилс\"") })
    }

    @Test fun `facebook 588 home and comments are not the reel viewer`() {
        // Home keeps the Reels page and its author button in the tree, off screen
        assertNull(facebook("facebook_588_home"))
        assertNull(facebook("facebook_588_comments"))
    }

    @Test fun `facebook in hindi is identified, the name before the label`() {
        val one = facebook("facebook_hindi_reel_1")?.fingerprint!!
        assertTrue(one.startsWith("ufzefry tcgjywh znzdzeadpcl|"))
        assertTrue("रील्स" !in one)
        assertEquals("Mdjf 4u", facebook("facebook_hindi_reel_2")?.fingerprint?.substringBefore('|'))
        assertNotEquals(facebook("facebook_hindi_reel_1"), facebook("facebook_hindi_reel_2"))
        assertEquals(ReelScreen("Jqfeufq Sscdk|Pammy ejt jczisruz"), facebook("facebook_hindi_feed_reel"))
    }

    // One real Facebook per language (dumps/facebook_languages): the Reels tab, and a reel opened from that reel's
    // author's profile. The author's name was replaced with "Test Author" in both, so each label must read exactly it.
    @Test fun `facebook is read in every built-in language`() {
        val dir = java.io.File(DumpNode::class.java.getResource("/dumps/facebook_languages")!!.toURI())
        val languages = dir.list()!!.filter { it.endsWith("_tab.xml") }.map { it.removeSuffix("_tab.xml") }.sorted()
        assertTrue(languages.size >= 70)
        for (language in languages) {
            val tab = facebook("facebook_languages/${language}_tab")?.fingerprint
            val feed = facebook("facebook_languages/${language}_feed")?.fingerprint
            assertNotNull("$language: Reels tab", tab)
            assertNotNull("$language: reel opened from a profile", feed)
            // A reel without a caption is its author alone
            assertEquals("$language: author", "Test Author", tab!!.substringBefore('|'))
            assertEquals("$language: author", "Test Author", feed!!.substringBefore('|'))
        }
    }

    @Test fun `finding the facebook viewer reads only the nodes that cover most of the screen`() {
        fun nodesRead(dump: String): Int {
            var count = 0
            class Counting(val node: ReelNode) : ReelNode by node {
                override fun child(index: Int): ReelNode? = node.child(index)?.let { count++; Counting(it) }
            }
            FacebookReelsDetector.read(Counting(DumpNode.load(dump)), DumpNode.PHONE)
            return count
        }
        // The home feed is the biggest tree and has no viewer: only the full-screen path is opened
        assertTrue(nodesRead("facebook_home") < 60)
        // On a reel, the viewer's path plus the author's subtree
        assertTrue(nodesRead("facebook_reel_1") < 120)
    }

    @Test fun `facebook detector only finds facebook`() {
        assertNull(facebook("instagram_reel_1"))
        assertNull(facebook("youtube_shorts_1"))
        assertNull(instagram("facebook_reel_1"))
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
        assertEquals(FacebookReelsDetector, Detectors.forPackage("com.facebook.katana"))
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
    override val parent: ReelNode? = null
    override fun findByViewId(id: String): List<ReelNode> =
        (listOf(this).filter { it.viewId == id } + children.flatMap { it.findByViewId(id) })
}
