package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SnapchatDetectorTest {

    private val sc = "com.snapchat.android:id/"

    private fun page(vararg texts: String, visible: Boolean = true, children: List<FakeNode> = emptyList()) = FakeNode(
        contentDescription = "opera_content_index:",
        isVisibleToUser = visible,
        children = texts.map { FakeNode(text = it, isVisibleToUser = visible) } + children,
    )

    private fun spotlight(vararg pages: FakeNode) = FakeNode(
        packageName = "com.snapchat.android",
        children = listOf(
            FakeNode(
                viewId = "${sc}spotlight_container",
                children = listOf(
                    FakeNode(viewId = "${sc}opera_viewer", children = pages.toList()),
                    FakeNode(children = listOf(FakeNode(text = "Map"), FakeNode(text = "Chat"), FakeNode(text = "Camera"))),
                ),
            ),
        ),
    )

    @Test
    fun `spotlight reel yields fingerprint from the page only`() {
        val fingerprint = (SnapchatDetector.detect(UiDump.load("snapchat_spotlight_1.xml")) as Detection.Reel).fingerprint
        // Creator then song; the tab bar and the survey card on this snap are left out
        assertEquals("sc_Test Author_Contains: Test Author", fingerprint.take(52))
    }

    @Test
    fun `different reels give different fingerprints`() {
        assertNotEquals(
            SnapchatDetector.detect(UiDump.load("snapchat_spotlight_1.xml")),
            SnapchatDetector.detect(UiDump.load("snapchat_spotlight_2.xml")),
        )
    }

    @Test
    fun `counters are ignored`() {
        val a = SnapchatDetector.detect(spotlight(page("Bob", "Contains: Song", "12.3K")))
        val b = SnapchatDetector.detect(spotlight(page("Bob", "Contains: Song", "12.4K")))
        assertEquals(Detection.Reel("sc_Bob_Contains: Song"), a)
        assertEquals(a, b)
    }

    @Test
    fun `neighbouring pages kept in the tree are ignored`() {
        val d = SnapchatDetector.detect(spotlight(page("Previous", visible = false), page("Bob"), page("Next", visible = false)))
        assertEquals(Detection.Reel("sc_Bob"), d)
    }

    @Test
    fun `survey appearing mid-snap keeps the fingerprint`() {
        val survey = FakeNode(
            viewId = "${sc}spotlight_cta_survey",
            children = listOf(FakeNode(text = "Is this video relevant to you?"), FakeNode(text = "Yes"), FakeNode(text = "No")),
        )
        val before = SnapchatDetector.detect(spotlight(page("Bob", "Contains: Song")))
        val after = SnapchatDetector.detect(spotlight(page("Bob", "Contains: Song", children = listOf(survey))))
        assertEquals(before, after)
    }

    @Test
    fun `no spotlight container is not reel screen`() {
        assertEquals(Detection.NotReelScreen, SnapchatDetector.detect(FakeNode(children = listOf(FakeNode(text = "Alice")))))
    }

    @Test
    fun `spotlight with only counters is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, SnapchatDetector.detect(spotlight(page("1,204"))))
    }

    @Test
    fun `spotlight without a snap page is unknown`() {
        assertEquals(Detection.ReelScreenUnknown, SnapchatDetector.detect(spotlight()))
    }
}
