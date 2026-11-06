package dev.vishnuv.realitycheck.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeCardTest {
    private val base = CardFacts(
        onboarded = true, deadNow = false, hitToday = true,
        notesNeedAsking = true, notesAsked = false,
        canPinWidget = true, hasWidget = false, widgetOffered = false,
        yesterdayCount = 20, yesterdayLimit = 50, watching = true,
    )

    @Test fun `notes are asked once the pet has been hit, before the widget`() {
        assertEquals(HomeCard.NOTES, homeCard(base))
        assertEquals(HomeCard.WIDGET, homeCard(base.copy(hitToday = false)))
    }

    @Test fun `notes aren't asked when allowed already or asked before`() {
        assertEquals(HomeCard.WIDGET, homeCard(base.copy(notesNeedAsking = false)))
        assertEquals(HomeCard.WIDGET, homeCard(base.copy(notesAsked = true)))
    }

    @Test fun `the widget comes after a survived day only`() {
        val noNotes = base.copy(notesAsked = true)
        assertNull(homeCard(noNotes.copy(yesterdayCount = 50)))
        // 0 reels yesterday isn't a day the pet lived through, it's a day nobody used
        assertNull(homeCard(noNotes.copy(yesterdayCount = 0)))
        assertNull(homeCard(noNotes.copy(watching = false)))
    }

    @Test fun `the widget isn't offered twice, or where it can't be placed, or when it's there`() {
        val noNotes = base.copy(notesAsked = true)
        assertNull(homeCard(noNotes.copy(widgetOffered = true)))
        assertNull(homeCard(noNotes.copy(canPinWidget = false)))
        assertNull(homeCard(noNotes.copy(hasWidget = true)))
    }

    @Test fun `phones that stop apps see the keep-running steps first, once, while watching`() {
        val stopper = base.copy(keepNeeded = true)
        assertEquals(HomeCard.KEEP, homeCard(stopper))
        assertEquals(HomeCard.NOTES, homeCard(stopper.copy(keepAsked = true)))
        assertEquals(HomeCard.NOTES, homeCard(stopper.copy(watching = false)))
        assertNull(homeCard(stopper.copy(onboarded = false)))
    }

    @Test fun `nothing during setup or on a dead day`() {
        assertNull(homeCard(base.copy(onboarded = false)))
        assertNull(homeCard(base.copy(deadNow = true)))
    }
}
