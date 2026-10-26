package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadPacerTest {
    private val pacer = ReadPacer(settleMs = 400, steadyMs = 1500)

    @Test fun `a swipe is read once it settles`() {
        assertEquals(1400L, pacer.onEvent(UiEvent.SWIPE, now = 1000))
    }

    @Test fun `each further swipe pushes the read back`() {
        pacer.onEvent(UiEvent.SWIPE, now = 1000)
        assertEquals(1600L, pacer.onEvent(UiEvent.SWIPE, now = 1200))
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
}
