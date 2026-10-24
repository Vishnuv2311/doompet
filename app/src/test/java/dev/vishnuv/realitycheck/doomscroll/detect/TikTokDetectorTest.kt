package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class TikTokDetectorTest {

    private fun feed(pkg: String, vararg fields: Pair<String, String>) = FakeNode(
        packageName = pkg,
        children = listOf(
            FakeNode(
                viewId = "$pkg:id/view_rootview",
                children = fields.map { (id, text) -> FakeNode(viewId = "$pkg:id/$id", text = text) },
            ),
        ),
    )

    @Test
    fun `trill title and desc fingerprint`() {
        val pkg = "com.ss.android.ugc.trill"
        val expected = "tt_${"t".hashCode()}_${"d".hashCode()}"
        assertEquals(Detection.Reel(expected), TikTokDetector(pkg).detect(feed(pkg, "title" to "t", "desc" to "d")))
    }

    @Test
    fun `musically falls back to wbs id`() {
        val pkg = "com.zhiliaoapp.musically"
        assertEquals(Detection.Reel("tt_${"t".hashCode()}"), TikTokDetector(pkg).detect(feed(pkg, "wbs" to "t")))
    }

    @Test
    fun `no rootview is not reel screen`() {
        val pkg = "com.zhiliaoapp.musically"
        assertEquals(Detection.NotReelScreen, TikTokDetector(pkg).detect(FakeNode(packageName = pkg)))
    }

    @Test
    fun `blank title is unknown`() {
        val pkg = "com.ss.android.ugc.trill"
        assertEquals(Detection.ReelScreenUnknown, TikTokDetector(pkg).detect(feed(pkg, "desc" to "d")))
    }
}
