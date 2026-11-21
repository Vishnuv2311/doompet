package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadPacerTest {
    private val pacer = ReadPacer(settleMs = 400, steadyMs = 1500, maxWaitMs = 500)

    @Test fun `a swipe is read once it settles`() {
        assertEquals(1400L, pacer.onEvent(UiEvent.SWIPE, now = 1000))
    }

    @Test fun `each further swipe pushes the read back`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        assertEquals(1450L, pacer.onEvent(UiEvent.SWIPE, now = 1050))
    }

    // A reel flicked past counts too: scrolling that never settles is still read
    @Test fun `scrolling that never settles is read after the longest wait`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        assertEquals(1500L, pacer.onEvent(UiEvent.SWIPE, now = 1200))
        assertEquals(1500L, pacer.onEvent(UiEvent.SWIPE, now = 1450))
    }

    @Test fun `the longest wait starts over after a read`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        pacer.onRead(now = 1500)
        assertEquals(1950L, pacer.onEvent(UiEvent.SWIPE, now = 1550))
        assertEquals(2050L, pacer.onEvent(UiEvent.SWIPE, now = 1800))
    }

    @Test fun `the longest wait starts over after leaving the app`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        pacer.cancel()
        assertEquals(5400L, pacer.onEvent(UiEvent.SWIPE, now = 5000))
    }

    @Test fun `a playing video is read at most every steady interval`() {
        pacer.onRead(now = 1000)
        assertEquals(2500L, pacer.onEvent(UiEvent.CONTENT, now = 1100))
    }

    @Test fun `content changes don't move a pending read`() {
        pacer.onRead(now = 0)
        pacer.onEvent(UiEvent.CONTENT, now = 100)
        assertEquals(1500L, pacer.onEvent(UiEvent.CONTENT, now = 900))
    }

    @Test fun `content changes don't delay a settling swipe`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        assertEquals(1400L, pacer.onEvent(UiEvent.CONTENT, now = 1100))
    }

    @Test fun `a swipe brings a slow steady read forward`() {
        pacer.onRead(now = 1000)
        pacer.onEvent(UiEvent.CONTENT, now = 1100)
        assertEquals(1500L, pacer.onEvent(UiEvent.SWIPE, now = 1100))
    }

    @Test fun `reading clears the pending read`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        pacer.onRead(now = 1400)
        assertNull(pacer.due)
    }

    @Test fun `leaving the app cancels the pending read`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        pacer.cancel()
        assertNull(pacer.due)
    }

    @Test fun `continuous content updates stay bounded and still read a completed swipe`() {
        val reads = mutableListOf<Long>()
        pacer.onRead(0)
        for (now in 10L..10_000L step 10) {
            if (now == 5100L) pacer.onEvent(UiEvent.SWIPE, now)
            val due = pacer.onEvent(UiEvent.CONTENT, now)!!
            if (due <= now) {
                reads += now
                pacer.onRead(now)
            }
        }
        assertEquals(listOf(1500L, 3000L, 4500L, 5500L, 7000L, 8500L, 10000L), reads)
    }
}
