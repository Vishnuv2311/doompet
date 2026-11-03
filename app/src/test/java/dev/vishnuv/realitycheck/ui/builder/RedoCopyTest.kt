package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.SceneJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedoCopyTest {
    private fun job(ultra: Boolean = false, freeFixUsed: Boolean = false) = SceneJob(
        id = "j", status = "done", description = "", style = "cartoon", frames = 10, hasPhoto = false,
        framesDone = 10, framesTotal = 10, revision = 1, packPath = null, error = null, refunded = false,
        createdAtMillis = 0, redo = null, ultra = ultra, freeFixUsed = freeFixUsed,
    )

    private fun state(selected: Int = 0, price: Int? = null, priceFailed: Boolean = false, credits: Int? = null, starting: Boolean = false) =
        RedoUiState(selected = (0 until selected).toSet(), price = price, priceFailed = priceFailed, credits = credits, starting = starting)

    @Test fun `a clip title reads as words`() {
        assertEquals("First strike", clipTitle("first_strike"))
        assertEquals("Idle", clipTitle("idle"))
    }

    @Test fun `the free fix is told only to a sheet scene that hasn't used it`() {
        assertEquals("Your first fix is free for up to 3 frames", freeFixNote(job(), 3))
        assertNull(freeFixNote(job(ultra = true), 3))
        assertNull(freeFixNote(job(freeFixUsed = true), 3))
        assertNull(freeFixNote(job(), 0))
        assertNull(freeFixNote(null, 3))
    }

    @Test fun `the remake button says what is missing, then what it costs`() {
        assertEquals("Tap the frames to fix", remakeButtonText(state()))
        assertEquals("Getting the price…", remakeButtonText(state(selected = 3)))
        assertEquals("Couldn't get the price", remakeButtonText(state(selected = 3, priceFailed = true)))
        assertEquals("Remake 3 frames · Free", remakeButtonText(state(selected = 3, price = 0)))
        assertEquals("Remake 1 frame · 1 credit", remakeButtonText(state(selected = 1, price = 1)))
        assertEquals("Remake 3 frames · 2 credits", remakeButtonText(state(selected = 3, price = 2)))
    }

    @Test fun `the button acts by what is chosen, running and owned`() {
        assertEquals(RedoAction.PICK, state().action)
        assertEquals(RedoAction.WAIT, state(selected = 2, price = 2, credits = 5, starting = true).action)
        assertEquals(RedoAction.WAIT, state(starting = true).action)
        assertEquals(RedoAction.WAIT, state(selected = 2).action)
        assertEquals(RedoAction.WAIT, state(selected = 2, price = 2).action)
        assertEquals(RedoAction.SHOP, state(selected = 2, price = 2, credits = 1).action)
        assertEquals(RedoAction.REMAKE, state(selected = 2, price = 2, credits = 2).action)
        assertEquals(RedoAction.REMAKE, state(selected = 3, price = 0, credits = 0).action)
    }

    @Test fun `the whole remake names its price when it is known`() {
        assertEquals("Remake the whole scene · 2 credits", wholeText(2))
        assertEquals("Remake the whole scene · 1 credit", wholeText(1))
        assertEquals("Remake the whole scene", wholeText(null))
    }

    @Test fun `opening the scene already open keeps what was chosen`() {
        assertEquals(true, alreadyOpen("a", "a", watching = true))
        assertEquals(false, alreadyOpen("a", "b", watching = true))
        assertEquals(false, alreadyOpen("a", "a", watching = false))
        assertEquals(false, alreadyOpen(null, "a", watching = false))
    }
}
