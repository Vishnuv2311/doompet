package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.cloud.ReportReason
import dev.vishnuv.realitycheck.market.MarketError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketSceneTest {
    @Test fun `a swipe on the pretend reel counts one, stops at the limit, then starts over`() {
        assertEquals(5, countAfterScroll(4, 30))
        assertEquals(30, countAfterScroll(29, 30))
        // At the limit it starts over, healthy
        assertEquals(0, countAfterScroll(30, 30))
        assertEquals(1, countAfterScroll(0, 0))
    }

    @Test fun `a try-out day runs to 30 at most, so a big limit doesn't take hundreds of taps`() {
        assertEquals(30, previewLimit(470))
        assertEquals(30, previewLimit(30))
        // A smaller limit stays the user's own
        assertEquals(12, previewLimit(12))
        assertEquals(1, previewLimit(0))
    }

    @Test fun `use reads getting while it downloads, then in use, and is off for a broken pack`() {
        assertEquals(UseLook.USE, pageUseLook(using = false, inUse = false, broken = false))
        assertEquals(UseLook.GETTING, pageUseLook(using = true, inUse = false, broken = false))
        assertEquals(UseLook.IN_USE, pageUseLook(using = false, inUse = true, broken = false))
        assertEquals(UseLook.OFF, pageUseLook(using = false, inUse = false, broken = true))
        // A scene already in use stays In use even if a later fetch of its pack broke
        assertEquals(UseLook.IN_USE, pageUseLook(using = false, inUse = true, broken = true))
    }

    @Test fun `the page says why a scene can't be used or reached, in the spec's words`() {
        assertEquals("This scene won't play. Pick another.", pageNotice(MarketError.Broken, broken = false))
        assertEquals("This scene won't play. Pick another.", pageNotice(null, broken = true))
        assertEquals("Connect, then try again.", pageNotice(MarketError.Offline, broken = false))
        assertNull(pageNotice(null, broken = false))
    }

    // What the page does with usedCount: the first value it sees is where it starts, then one announcement per rise
    private fun announcements(start: Int, seen: List<Int>): Int {
        var announced = start
        return seen.count { used -> announcesUse(announced, used).also { announced = used } }
    }

    @Test fun `one Use it is announced exactly once`() {
        assertEquals(1, announcements(0, listOf(0, 1)))
        // Recomposing with the same count says nothing more
        assertEquals(1, announcements(0, listOf(0, 1, 1)))
    }

    @Test fun `opening a used scene again announces nothing`() {
        // The page remembered 1 from the last visit and the model starts again at 0
        assertEquals(0, announcements(1, listOf(1, 0)))
        // A fresh page over a reset model
        assertEquals(0, announcements(0, listOf(0)))
        // And a Use it on the reopened page is announced once
        assertEquals(1, announcements(1, listOf(0, 1)))
    }

    @Test fun `the pretend reel's tints come round again as it goes forward`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 0, 1), (0..6).map { reelTint(it) })
        assertEquals(2, reelTint(1_000_002))
    }

    @Test fun `sizes read as a file manager says them`() {
        assertEquals("900 B", formatSize(900))
        assertEquals("412 KB", formatSize(412_345))
        assertEquals("1.2 MB", formatSize(1_240_000))
        assertEquals("31.9 MB", formatSize(31_999_999))
    }

    @Test fun `every report reason has its own plain label`() {
        assertEquals(6, ReportReason.entries.map { it.label }.toSet().size)
        assertEquals("Something else", ReportReason.OTHER.label)
    }

    @Test fun `a report that fails says why by error`() {
        assertEquals("Connect, then try again.", reportErrorLine(MarketError.Offline))
        assertEquals("This scene left the market.", reportErrorLine(MarketError.Gone))
        listOf(MarketError.Broken, MarketError.SignedOut, MarketError.Refused).forEach {
            assertEquals("Couldn't send. Try again.", reportErrorLine(it))
        }
    }

    @Test fun `hiding names the creator by handle`() {
        assertEquals("Hide scenes by @maker.3", hideLabel("maker.3"))
    }
}
