package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketReportReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketSceneTest {
    @Test fun `a swipe on the pretend reel counts one and stops at the limit`() {
        assertEquals(5, countAfterScroll(4, 30))
        assertEquals(30, countAfterScroll(30, 30))
        assertEquals(1, countAfterScroll(0, 0))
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
        assertEquals("This scene can't be used.", pageNotice(MarketError.Broken, broken = false))
        assertEquals("This scene can't be used.", pageNotice(null, broken = true))
        assertEquals("Can't reach the market.", pageNotice(MarketError.Offline, broken = false))
        assertNull(pageNotice(null, broken = false))
    }

    @Test fun `sizes read as a file manager says them`() {
        assertEquals("900 B", formatSize(900))
        assertEquals("412 KB", formatSize(412_345))
        assertEquals("1.2 MB", formatSize(1_240_000))
        assertEquals("31.9 MB", formatSize(31_999_999))
    }

    @Test fun `every report reason has its own plain label, in the six-reason order`() {
        val labels = MarketReportReason.entries.map { it.label() }
        assertEquals(6, labels.toSet().size)
        assertEquals(
            listOf("sexual", "violent", "hate", "real_person", "copied", "other"),
            MarketReportReason.entries.map { it.wire },
        )
        assertEquals("Something else", MarketReportReason.OTHER.label())
    }

    @Test fun `a report that fails says why by error`() {
        assertEquals("Can't reach the market.", reportErrorLine(MarketError.Offline))
        assertEquals("This scene isn't in the market any more.", reportErrorLine(MarketError.Gone))
        listOf(MarketError.Broken, MarketError.SignedOut, MarketError.Refused).forEach {
            assertTrue(reportErrorLine(it).startsWith("Couldn't send that"))
        }
    }

    @Test fun `hiding names the creator by handle`() {
        assertEquals("Hide scenes by @maker.3", hideLabel("maker.3"))
    }
}
