package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeDetectorTest {

    private val yt = "com.google.android.youtube:id/"

    private fun shortsTree(vararg texts: String, pageId: Any? = null) = FakeNode(
        packageName = "com.google.android.youtube",
        children = listOf(
            FakeNode(viewId = "${yt}reel_recycler"),
            FakeNode(viewId = "${yt}reel_player_page_content", stableId = pageId, children = texts.map { FakeNode(contentDescription = it) }),
        ),
    )

    @Test
    fun `late overlay label on the same page keeps the fingerprint`() {
        val detector = YouTubeDetector()
        val first = detector.detect(shortsTree("Go to channel @catvideos", "Cat learns to open the fridge", pageId = 1))
        val later = detector.detect(shortsTree("Go to channel @catvideos", "Search what you see, ,", "Cat learns to open the fridge", pageId = 1))
        assertEquals(first, later)
    }

    @Test
    fun `next page from the same channel is a new reel`() {
        val detector = YouTubeDetector()
        val first = detector.detect(shortsTree("Go to channel @catvideos", "Cat learns to open the fridge", pageId = 1))
        val next = detector.detect(shortsTree("Go to channel @catvideos", "Cat steals a whole sandwich", pageId = 2))
        assertNotEquals(first, next)
    }

    @Test
    fun `shorts reel yields fingerprint`() {
        assertTrue(YouTubeDetector().detect(UiDump.load("youtube_shorts_1.xml")) is Detection.Reel)
    }

    @Test
    fun `different reels give different fingerprints`() {
        val a = YouTubeDetector().detect(UiDump.load("youtube_shorts_1.xml")) as Detection.Reel
        val b = YouTubeDetector().detect(UiDump.load("youtube_shorts_2.xml")) as Detection.Reel
        assertNotEquals(a.fingerprint, b.fingerprint)
    }

    @Test
    fun `comments open is not a reel screen`() {
        assertEquals(Detection.NotReelScreen, YouTubeDetector().detect(UiDump.load("youtube_shorts_comments.xml")))
    }

    @Test
    fun `home feed is not a reel screen`() {
        assertEquals(Detection.NotReelScreen, YouTubeDetector().detect(UiDump.load("youtube_home.xml")))
    }

    @Test
    fun `progress text does not change fingerprint`() {
        val a = YouTubeDetector().detect(shortsTree("0 minutes 3 seconds of 30 seconds", "Go to channel @catvideos", "A very long video title here"))
        val b = YouTubeDetector().detect(shortsTree("0 minutes 9 seconds of 30 seconds", "Go to channel @catvideos", "A very long video title here"))
        assertEquals(a, b)
        assertEquals(Detection.Reel("yt_catvideos_A very long video title here"), a)
    }

    @Test
    fun `feed with no text is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, YouTubeDetector().detect(shortsTree()))
    }

    @Test
    fun `fingerprints the visible page, not a recycled offscreen one`() {
        fun page(handle: String, visible: Boolean) = FakeNode(
            viewId = "${yt}reel_player_page_content",
            isVisibleToUser = visible,
            children = listOf(FakeNode(contentDescription = "Go to channel @$handle")),
        )
        val root = FakeNode(
            children = listOf(
                FakeNode(viewId = "${yt}reel_recycler", children = listOf(page("previous", false), page("current", true))),
            ),
        )
        assertEquals(Detection.Reel("yt_current_"), YouTubeDetector().detect(root))
    }

    @Test
    fun `handle-less reels with shared button labels still differ`() {
        val a = YouTubeDetector().detect(shortsTree("See more videos using this sound", "like this video along with 91 thousand other people"))
        val b = YouTubeDetector().detect(shortsTree("See more videos using this sound", "like this video along with 38 thousand other people"))
        assertTrue(a is Detection.Reel)
        assertNotEquals(a, b)
    }

    @Test
    fun `title is preferred over subscribe label`() {
        val d = YouTubeDetector().detect(shortsTree("Go to channel @catvideos", "Subscribe to @catvideos.", "Cat learns to open the fridge"))
        assertEquals(Detection.Reel("yt_catvideos_Cat learns to open the fridge"), d)
    }

    @Test
    fun `remix label is not taken as the title`() {
        val d = YouTubeDetector().detect(shortsTree("Go to channel @catvideos", "Remix this Short along with 3 others", "Cat learns to open the fridge"))
        assertEquals(Detection.Reel("yt_catvideos_Cat learns to open the fridge"), d)
    }

    @Test
    fun `invisible recycler is not a reel screen`() {
        val root = FakeNode(children = listOf(FakeNode(viewId = "${yt}reel_recycler", isVisibleToUser = false)))
        assertEquals(Detection.NotReelScreen, YouTubeDetector().detect(root))
    }
}
