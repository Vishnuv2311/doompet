package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiDumpTest {

    @Test
    fun `parses youtube shorts dump`() {
        val root = UiDump.load("youtube_shorts_1.xml")
        assertEquals("com.google.android.youtube", root.packageName)
        assertTrue(root.findByViewId("com.google.android.youtube:id/reel_recycler").isNotEmpty())
    }

    @Test
    fun `bfs stops at cap`() {
        val root = UiDump.load("youtube_home.xml")
        assertEquals(5, root.bfs(5).count())
    }
}
