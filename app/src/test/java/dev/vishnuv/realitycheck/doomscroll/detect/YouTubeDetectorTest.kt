package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeDetectorTest {

    private val yt = "com.google.android.youtube:id/"

    private fun shortsTree(vararg texts: String) = FakeNode(
        packageName = "com.google.android.youtube",
        children = listOf(
            FakeNode(viewId = "${yt}reel_recycler"),
            FakeNode(viewId = "${yt}reel_player_page_content", children = texts.map { FakeNode(contentDescription = it) }),
        ),
    )

    @Test
    fun `shorts reel yields fingerprint`() {
        assertTrue(YouTubeDetector.detect(UiDump.load("youtube_shorts_1.xml")) is Detection.Reel)
    }

    @Test
    fun `different reels give different fingerprints`() {
        val a = YouTubeDetector.detect(UiDump.load("youtube_shorts_1.xml")) as Detection.Reel
        val b = YouTubeDetector.detect(UiDump.load("youtube_shorts_2.xml")) as Detection.Reel
        assertNotEquals(a.fingerprint, b.fingerprint)
    }

    @Test
    fun `comments open is not a reel screen`() {
        assertEquals(Detection.NotReelScreen, YouTubeDetector.detect(UiDump.load("youtube_shorts_comments.xml")))
    }

    @Test
    fun `home feed is not a reel screen`() {
        assertEquals(Detection.NotReelScreen, YouTubeDetector.detect(UiDump.load("youtube_home.xml")))
    }

    @Test
    fun `progress text does not change fingerprint`() {
        val a = YouTubeDetector.detect(shortsTree("0 minutes 3 seconds of 30 seconds", "Go to channel @catvideos", "A very long video title here"))
        val b = YouTubeDetector.detect(shortsTree("0 minutes 9 seconds of 30 seconds", "Go to channel @catvideos", "A very long video title here"))
        assertEquals(a, b)
        assertEquals(Detection.Reel("yt_catvideos_Go to channel @catvideos"), a)
    }

    @Test
    fun `feed with no text is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, YouTubeDetector.detect(shortsTree()))
    }

    @Test
    fun `invisible recycler is not a reel screen`() {
        val root = FakeNode(children = listOf(FakeNode(viewId = "${yt}reel_recycler", isVisibleToUser = false)))
        assertEquals(Detection.NotReelScreen, YouTubeDetector.detect(root))
    }
}
