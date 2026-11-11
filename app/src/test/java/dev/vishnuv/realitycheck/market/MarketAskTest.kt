package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.SubmissionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketAskTest {
    private fun state(status: String, listingId: String? = null) = SubmissionState(status, null, listingId)
    private fun chip(status: SubmissionState?, live: String? = null) = marketChip(canSubmit = true, statusLoaded = true, status = status, liveListing = live)

    @Test
    fun `no chip until the scene is known to be one the user can send`() {
        assertNull(marketChip(canSubmit = null, statusLoaded = true, status = null, liveListing = null))
        assertNull(marketChip(canSubmit = false, statusLoaded = true, status = null, liveListing = null))
        assertNull(marketChip(canSubmit = true, statusLoaded = false, status = null, liveListing = null))
    }

    @Test
    fun `a scene never sent, or taken out by its maker, is only on the phone`() {
        assertEquals(MarketChip.ONLY_HERE, chip(null))
        assertEquals(MarketChip.ONLY_HERE, chip(state("withdrawn")))
        assertEquals(MarketChip.ONLY_HERE, chip(state("something-new")))
    }

    @Test
    fun `each submission status has its chip`() {
        assertEquals(MarketChip.CHECKING, chip(state("checking")))
        assertEquals(MarketChip.WAITING, chip(state("waiting")))
        assertEquals(MarketChip.WAITING, chip(state("approved")))
        assertEquals(MarketChip.LIVE, chip(state("live", "l1")))
        assertEquals(MarketChip.REFUSED, chip(state("refused")))
        assertEquals(MarketChip.TAKEN_OUT, chip(state("removed")))
    }

    @Test
    fun `a live listing counts when the latest submission says nothing about it`() {
        assertEquals(MarketChip.LIVE, chip(null, live = "l1"))
        assertEquals(MarketChip.LIVE, chip(state("withdrawn"), live = "l1"))
    }

    @Test
    fun `the pet asks about a scene only on the phone, once a day`() {
        assertTrue(marketAskDue(MarketChip.ONLY_HERE, lastAskDay = null, today = "2026-11-11"))
        assertTrue(marketAskDue(MarketChip.ONLY_HERE, lastAskDay = "2026-11-10", today = "2026-11-11"))
        assertFalse(marketAskDue(MarketChip.ONLY_HERE, lastAskDay = "2026-11-11", today = "2026-11-11"))
    }

    @Test
    fun `the pet never asks about a scene already sent or not the user's`() {
        for (c in MarketChip.entries - MarketChip.ONLY_HERE) assertFalse(c.name, marketAskDue(c, null, "2026-11-11"))
        assertFalse(marketAskDue(null, null, "2026-11-11"))
    }

    @Test
    fun `the share tip shows once, and not while the pet is asking`() {
        assertTrue(marketTipDue(MarketChip.ONLY_HERE, tipShown = false, asking = false))
        assertFalse(marketTipDue(MarketChip.ONLY_HERE, tipShown = true, asking = false))
        assertFalse(marketTipDue(MarketChip.ONLY_HERE, tipShown = false, asking = true))
        assertFalse(marketTipDue(MarketChip.WAITING, tipShown = false, asking = false))
        assertFalse(marketTipDue(null, tipShown = false, asking = false))
    }
}
