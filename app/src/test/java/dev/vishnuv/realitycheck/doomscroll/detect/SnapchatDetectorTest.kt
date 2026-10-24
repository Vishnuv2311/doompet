package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class SnapchatDetectorTest {

    @Test
    fun `spotlight texts fingerprint ignores counters`() {
        val root = FakeNode(
            packageName = "com.snapchat.android",
            children = listOf(
                FakeNode(viewId = "com.snapchat.android:id/spotlight_container"),
                FakeNode(text = "Bob"),
                FakeNode(text = "12.3K"),
                FakeNode(contentDescription = "Alice"),
            ),
        )
        assertEquals(Detection.Reel("sc_Alice_Bob"), SnapchatDetector.detect(root))
    }

    @Test
    fun `no spotlight container is not reel screen`() {
        assertEquals(Detection.NotReelScreen, SnapchatDetector.detect(FakeNode(children = listOf(FakeNode(text = "Alice")))))
    }

    @Test
    fun `spotlight with only counters is unknown`() {
        val root = FakeNode(children = listOf(FakeNode(viewId = "com.snapchat.android:id/spotlight_container"), FakeNode(text = "1,204")))
        assertEquals(Detection.ReelScreenUnknown, SnapchatDetector.detect(root))
    }
}
