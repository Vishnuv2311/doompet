package dev.vishnuv.realitycheck.reel

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorConfigTest {
    @After fun builtIn() = Detectors.use(DetectorConfig())

    @Test fun `no document keeps the built-in ids`() {
        assertEquals(DetectorConfig(), DetectorConfig.parse(null))
        assertEquals(DetectorConfig(), DetectorConfig.parse(emptyMap()))
    }

    @Test fun `a renamed view replaces only its own field`() {
        val c = DetectorConfig.parse(mapOf("instagram" to mapOf("pager" to "clips_pager_v2")))
        assertEquals(ViewIds("clips_pager_v2"), c.instagram.pager)
        assertEquals(InstagramIds().video, c.instagram.video)
        assertEquals(YouTubeIds(), c.youtube)
    }

    @Test fun `values that aren't view ids or labels keep the built-in ones`() {
        val c = DetectorConfig.parse(
            mapOf(
                "instagram" to mapOf("pager" to "com.instagram.android:id/x", "video" to "", "caption" to 42, "reelBy" to listOf("", "  ", 7)),
                "youtube" to mapOf("channel" to "Go to channel ", "of" to emptyList<String>()),
                "snapchat" to "not a map",
            ),
        )
        assertEquals(DetectorConfig(), c)
    }

    @Test fun `labels are lists, so translations can be added`() {
        val c = DetectorConfig.parse(mapOf("youtube" to mapOf("channel" to listOf("Go to channel ", "चैनल पर जाएं ", "Go to channel "))))
        assertEquals(listOf("Go to channel ", "चैनल पर जाएं "), c.youtube.channel)
    }

    @Test fun `a detector reads with the ids it was given`() {
        val dump = DumpNode.load("instagram_reel_1")
        assertNotNull(InstagramReels(InstagramIds()).read(dump, DumpNode.PHONE)?.fingerprint)
        // Instagram renamed its pager: the old id finds no viewer
        assertNull(InstagramReels(InstagramIds(pager = ViewIds("clips_pager_v2"))).read(dump, DumpNode.PHONE))
        // Only another language's label: the viewer is found, the reel isn't told apart
        assertEquals(ReelScreen(null), InstagramReels(InstagramIds(reelBy = listOf("Reel de "))).read(dump, DumpNode.PHONE))
        // Both languages: counted again
        assertNotNull(InstagramReels(InstagramIds(reelBy = listOf("Reel de ", "Reel by "))).read(dump, DumpNode.PHONE)?.fingerprint)
    }

    @Test fun `the server's config replaces the detectors in use`() {
        val dump = DumpNode.load("youtube_shorts_1")
        assertNotNull(Detectors.forPackage(Detectors.YOUTUBE)!!.read(dump, DumpNode.PHONE)?.fingerprint)
        Detectors.use(DetectorConfig(youtube = YouTubeIds(recycler = ViewIds("reel_recycler_v2"))))
        assertNull(Detectors.forPackage(Detectors.YOUTUBE)!!.read(dump, DumpNode.PHONE))
    }

    @Test fun `old and new names of a view both work, during a rollout`() {
        val c = DetectorConfig.parse(mapOf("instagram" to mapOf("pager" to listOf("clips_pager_v2", "clips_viewer_view_pager", "bad id!"))))
        assertEquals(ViewIds("clips_pager_v2", "clips_viewer_view_pager"), c.instagram.pager)
        // This dump is the old version: the old name still finds the viewer
        val old = DumpNode.load("instagram_reel_1")
        assertNotNull(InstagramReels(c.instagram).read(old, DumpNode.PHONE)?.fingerprint)
    }

    @Test fun `the name that worked last is tried first`() {
        val calls = mutableListOf<String>()
        val root = object : ReelNode by DumpNode.load("instagram_reel_1") {
            override fun findByViewId(id: String): List<ReelNode> {
                calls += id
                return DumpNode.load("instagram_reel_1").findByViewId(id)
            }
        }
        val ids = ViewIds("clips_pager_v2", "clips_viewer_view_pager")
        ids.find(root, "com.instagram.android:id/")
        calls.clear()
        assertEquals(1, ids.find(root, "com.instagram.android:id/").size)
        assertEquals(listOf("com.instagram.android:id/clips_viewer_view_pager"), calls)
    }

    @Test fun `statistics name reel apps without their package`() {
        assertEquals("instagram", Detectors.shortName(Detectors.INSTAGRAM))
        assertNull(Detectors.shortName("com.example.notes"))
    }
}
