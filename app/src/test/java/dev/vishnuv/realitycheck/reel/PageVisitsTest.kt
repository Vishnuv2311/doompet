package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PageVisitsTest {
    private val fbl = Detectors.FACEBOOK_LITE

    @Test fun `the same page keeps its fingerprint`() {
        val visits = PageVisits()
        val first = visits.fingerprint(fbl, "page A", now = 1)
        // A pause, an opened caption or a playing video read again: still page A
        assertEquals(first, visits.fingerprint(fbl, "page A", now = 2))
        assertEquals(first, visits.fingerprint(fbl, "page A", now = 3))
    }

    @Test fun `every settled swipe is a new reel, a swipe back too`() {
        val visits = PageVisits()
        val a = visits.fingerprint(fbl, "page A", now = 1)
        val b = visits.fingerprint(fbl, "page B", now = 2)
        // The pager reuses page A's view for the next reel, or the user swipes back: both count
        val again = visits.fingerprint(fbl, "page A", now = 3)
        assertEquals(3, setOf(a, b, again).size)
    }

    @Test fun `fingerprints differ after a restart`() {
        // A new service gets a new object, and a page seen before the restart is no reason to skip one after it
        assertNotEquals(PageVisits().fingerprint(fbl, "page A", now = 1), PageVisits().fingerprint(fbl, "page A", now = 2))
    }

    @Test fun `the same view in another app is another page`() {
        val visits = PageVisits()
        val first = visits.fingerprint(fbl, "page A", now = 1)
        assertNotEquals(first, visits.fingerprint("other.app", "page A", now = 2))
    }
}
