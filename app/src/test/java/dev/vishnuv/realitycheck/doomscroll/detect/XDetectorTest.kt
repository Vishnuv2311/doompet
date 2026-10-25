package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XDetectorTest {

    private fun viewerTree(vararg texts: String) = FakeNode(
        packageName = "com.twitter.android",
        children = listOf(FakeNode(viewId = "VideoTab", children = texts.map { FakeNode(text = it) })),
    )

    private val timeline = FakeNode(packageName = "com.twitter.android", children = listOf(FakeNode(viewId = "timeline_post")))

    @Test
    fun `opening video is not counted`() {
        assertEquals(Detection.ReelScreenUnknown, XDetector().detect(UiDump.load("x_video_1.xml")))
    }

    @Test
    fun `video reached by swiping is counted`() {
        val detector = XDetector()
        detector.detect(UiDump.load("x_video_1.xml"))
        assertTrue(detector.detect(UiDump.load("x_video_2.xml")) is Detection.Reel)
    }

    @Test
    fun `timeline is not a reel screen`() {
        assertEquals(Detection.NotReelScreen, XDetector().detect(UiDump.load("x_timeline.xml")))
    }

    @Test
    fun `swiping back to the opening video does not count it`() {
        val detector = XDetector()
        detector.detect(viewerTree("@first", "Opening video caption"))
        detector.detect(viewerTree("@second", "Swiped video caption"))
        assertEquals(Detection.ReelScreenUnknown, detector.detect(viewerTree("@first", "Opening video caption")))
    }

    @Test
    fun `leaving the viewer makes the next opened video free again`() {
        val detector = XDetector()
        detector.detect(viewerTree("@first", "Opening video caption"))
        detector.detect(timeline)
        assertEquals(Detection.ReelScreenUnknown, detector.detect(viewerTree("@other", "Another opened video")))
    }

    @Test
    fun `changing counts and timer keep the fingerprint`() {
        val detector = XDetector()
        detector.detect(viewerTree("@first", "Opening video caption"))
        val a = detector.detect(viewerTree("Cat Person", "@cats", "Cat opens the fridge", "6.9K", "-0:38"))
        val b = detector.detect(viewerTree("Cat Person", "@cats", "Cat opens the fridge", "7K", "-0:31"))
        assertEquals(Detection.Reel("x_cats_Cat opens the fridge"), a)
        assertEquals(a, b)
    }

    @Test
    fun `next video from the same author is a new reel`() {
        val detector = XDetector()
        detector.detect(viewerTree("@first", "Opening video caption"))
        val a = detector.detect(viewerTree("@cats", "Cat opens the fridge"))
        val b = detector.detect(viewerTree("@cats", "Cat steals a sandwich"))
        assertNotEquals(a, b)
    }

    @Test
    fun `viewer without a handle is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, XDetector().detect(viewerTree("-0:38", "1x")))
    }

    @Test
    fun `hidden video tab is not a reel screen`() {
        val root = FakeNode(children = listOf(FakeNode(viewId = "VideoTab", isVisibleToUser = false)))
        assertEquals(Detection.NotReelScreen, XDetector().detect(root))
    }
}
