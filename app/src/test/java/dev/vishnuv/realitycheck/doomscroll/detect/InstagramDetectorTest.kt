package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramDetectorTest {

    private val ig = "com.instagram.android:id/"

    private fun reel(
        caption: String? = "Sunset at the beach",
        pagerVisible: Boolean = true,
        extra: List<FakeNode> = emptyList(),
    ) = FakeNode(
        packageName = "com.instagram.android",
        children = listOf(
            // Real layout: media and caption live inside the pager's pages
            FakeNode(
                viewId = "${ig}clips_viewer_view_pager",
                isVisibleToUser = pagerVisible,
                children = listOf(
                    FakeNode(viewId = "${ig}clips_video_container", contentDescription = "Reel by alice. Double tap to play or pause."),
                    FakeNode(
                        viewId = "${ig}clips_caption_component",
                        children = listOfNotNull(caption?.let { FakeNode(contentDescription = it) }),
                    ),
                ),
            ),
        ) + extra,
    )

    @Test
    fun `reel with caption yields fingerprint`() {
        val expected = "ig_${"Reel by alice. Double tap to play or pause.".hashCode()}_Sunset at the beach"
        assertEquals(Detection.Reel(expected), InstagramDetector.detect(reel()))
    }

    @Test
    fun `comment box open is not reel screen`() {
        val box = FakeNode(viewId = "${ig}layout_comment_thread_edittext_multiline")
        assertEquals(Detection.NotReelScreen, InstagramDetector.detect(reel(extra = listOf(box))))
    }

    @Test
    fun `snackbar is not reel screen`() {
        val snackbar = FakeNode(viewId = "${ig}igds_snackbar")
        assertEquals(Detection.NotReelScreen, InstagramDetector.detect(reel(extra = listOf(snackbar))))
    }

    @Test
    fun `invisible pager is not reel screen`() {
        assertEquals(Detection.NotReelScreen, InstagramDetector.detect(reel(pagerVisible = false)))
    }

    @Test
    fun `missing caption is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, InstagramDetector.detect(reel(caption = null)))
    }

    @Test
    fun `different captions differ`() {
        assertNotEquals(InstagramDetector.detect(reel(caption = "first caption")), InstagramDetector.detect(reel(caption = "second caption")))
    }

    @Test
    fun `mid-swipe uses the page covering most of the screen`() {
        fun page(name: String, height: Int) = FakeNode(
            boundsHeight = height,
            children = listOf(
                FakeNode(viewId = "${ig}clips_video_container", contentDescription = "Reel by $name. Double tap to play or pause."),
                FakeNode(viewId = "${ig}clips_caption_component", children = listOf(FakeNode(contentDescription = "caption of $name"))),
            ),
        )
        val root = FakeNode(
            children = listOf(
                FakeNode(
                    viewId = "${ig}clips_viewer_view_pager",
                    children = listOf(FakeNode(className = "androidx.recyclerview.widget.RecyclerView", children = listOf(page("old", 300), page("new", 2000)))),
                ),
            ),
        )
        val expected = "ig_${"Reel by new. Double tap to play or pause.".hashCode()}_caption of new"
        assertEquals(Detection.Reel(expected), InstagramDetector.detect(root))
    }

    @Test
    fun `real reels yield different fingerprints`() {
        val a = InstagramDetector.detect(UiDump.load("instagram_reel_1.xml"))
        val b = InstagramDetector.detect(UiDump.load("instagram_reel_2.xml"))
        assertTrue(a is Detection.Reel && b is Detection.Reel)
        assertNotEquals(a, b)
    }

    @Test
    fun `real comments sheet is not reel screen`() {
        assertEquals(Detection.NotReelScreen, InstagramDetector.detect(UiDump.load("instagram_reel_comments.xml")))
    }
}
