package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.ui.shop.FreeRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MakeStateTest {
    private val ready = MakeState(signedIn = true, description = "a car", serverStops = listOf(20), frames = 20, price = 1, credits = 5)

    @Test fun `stops come from the server, and a remade scene keeps its own count`() {
        assertEquals(listOf(10, 20, 30), MakeState(serverStops = listOf(10, 20, 30), frames = 20).stops)
        assertEquals(listOf(10, 20, 30, 64), MakeState(serverStops = listOf(10, 20, 30), frames = 64).stops)
    }

    @Test fun `nothing is offered before the server answers`() {
        assertEquals(emptyList<Int>(), MakeState().stops)
    }

    @Test fun `Make waits for a frame count and a price`() {
        assertTrue(ready.canMake)
        assertFalse(ready.copy(frames = null).canMake)
        assertFalse(ready.copy(price = null).canMake)
    }

    @Test fun `Make needs enough credits at the price`() {
        assertFalse(ready.copy(price = 6).canMake)
        assertTrue(ready.copy(price = 5).canMake)
    }

    @Test fun `Ultra Thinking is off by default`() {
        assertFalse(MakeState().ultra)
    }

    private fun job(status: String, error: String? = null, refunded: Boolean = false) = SceneJob(
        id = "j1", status = status, description = "a car", style = "CARTOON", frames = 20, hasPhoto = false,
        framesDone = 3, framesTotal = 20, revision = 0, packPath = null, error = error, refunded = refunded,
        createdAtMillis = 0, redo = null,
    )

    @Test fun actions() {
        assertEquals(MakeAction.UNAVAILABLE, ready.copy(available = false).action)
        assertEquals(MakeAction.SIGN_IN, ready.copy(signedIn = false).action)
        assertEquals(MakeAction.WAIT, ready.copy(starting = true).action)
        assertEquals(MakeAction.WAIT, ready.copy(price = null).action)
        assertEquals(MakeAction.SHOP, ready.copy(credits = 1, price = 2).action)
        assertEquals(MakeAction.MAKE, ready.copy(credits = 9, price = 2).action)
        assertEquals(MakeAction.WAIT, ready.copy(description = " ", photo = null).action)
    }

    @Test fun phases() {
        assertEquals(MakePhase.Compose, ready.phase)
        val running = job("running")
        assertEquals(MakePhase.Waiting(running), ready.copy(job = running).phase)
        assertEquals(MakePhase.Ready("p1"), ready.copy(job = job("done"), madeLocalId = "p1").phase)
        assertEquals(MakePhase.Arriving(true), ready.copy(job = job("done"), fetchFailed = true).phase)
        assertEquals(MakePhase.Arriving(false), ready.copy(job = job("done")).phase)
        val failed = ready.copy(job = job("failed", error = "Couldn't make it", refunded = true))
        assertEquals(MakePhase.Compose, failed.phase)
        assertEquals("Couldn't make it. Your credits are back.", failed.failure)
        assertNull(ready.failure)
        assertNull(ready.copy(job = running).failure)
    }

    @Test fun buttonText() {
        assertEquals("Sign in with Google", makeButtonText(ready.copy(signedIn = false)))
        assertEquals("Starting\u2026", makeButtonText(ready.copy(starting = true)))
        assertEquals("Getting the price\u2026", makeButtonText(ready.copy(price = null)))
        assertEquals("Couldn't get the price", makeButtonText(ready.copy(price = null, priceFailed = true)))
        assertEquals("Make scene \u00b7 1 credit", makeButtonText(ready))
        assertEquals("Make scene \u00b7 2 credits", makeButtonText(ready.copy(price = 2)))
        assertEquals("Our AI isn't in this version yet", makeButtonText(ready.copy(available = false)))
    }

    @Test fun balance() {
        assertEquals("You have 9 credits", balanceText(9))
        assertEquals("You have 1 credit", balanceText(1))
        assertNull(balanceText(null))
    }

    @Test fun waitRanges() {
        val w = mapOf(10 to 2..6, 20 to 5..15, 30 to 20..45)
        assertEquals(5..15, waitRange(w, 20))
        assertEquals(20..45, waitRange(w, 25))
        assertEquals(20..45, waitRange(w, 40))
        assertNull(waitRange(emptyMap(), 20))
    }

    @Test fun noRangeNoTime() {
        assertEquals("Usually 5 to 15 minutes. You can leave: it keeps going without you.", waitLine(5..15))
        assertEquals("You can leave: it keeps going without you.", waitLine(null))
    }

    @Test fun brief() {
        assertEquals("Like the photo \u00b7 20 frames \u00b7 2 credits", briefLine(KitStyle.PHOTO, 20, 2))
        assertEquals("Like the photo \u00b7 20 frames", briefLine(KitStyle.PHOTO, 20, null))
    }

    @Test fun fewer() {
        val stops = listOf(10, 20, 30)
        val prices = mapOf(10 to 1, 20 to 2)
        assertEquals(10, fewerFramesThatFit(stops, prices, balance = 1, current = 20))
        assertNull(fewerFramesThatFit(stops, prices, balance = 0, current = 20))
        val shop = ready.copy(serverStops = stops, frames = 20, price = 2, credits = 1, stopPrices = mapOf(10 to 1))
        assertEquals(MakeAction.SHOP, shop.action)
        assertEquals(listOf(FreeRoute.FewerFrames(10, 1), FreeRoute.YourAi), freeRoutes(shop))
        assertEquals(listOf(FreeRoute.YourAi), freeRoutes(shop.copy(stopPrices = emptyMap())))
    }
}
