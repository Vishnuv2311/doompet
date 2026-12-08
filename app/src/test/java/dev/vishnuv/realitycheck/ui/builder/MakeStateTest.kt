package dev.vishnuv.realitycheck.ui.builder

import android.net.TestUri
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.cloud.StartFailure
import dev.vishnuv.realitycheck.cloud.startFailure
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketError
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
        assertTrue(ready.canMake())
        assertFalse(ready.copy(frames = null).canMake())
        assertFalse(ready.copy(price = null).canMake())
    }

    @Test fun `Make needs enough credits at the price`() {
        assertFalse(ready.copy(price = 6).canMake())
        assertTrue(ready.copy(price = 5).canMake())
    }

    private val listing = Listing(
        id = "6f1c0d2e-1b7a-4c3e-9a51-2f4b8d7e6a10", name = "Moth vs Lamp", idea = "A moth. Lamps fall on it.",
        style = KitStyle.CLAY, frames = 24, bytes = 1, stages = listOf(0f), stills = listOf("s"), pack = "p", revision = 1,
        handle = "moth.ball", creator = "0123456789abcdef", sets = emptyList(), rank = 0, publishedAt = 0,
    )
    private val photo = TestUri()
    private val remix = ready.copy(fromListing = listing, listingId = listing.id, description = listing.idea)

    @Test fun `from a listing, Make needs a photo and a price`() {
        assertFalse(remix.copy(photo = null, price = 2).canMake())
        assertTrue(remix.copy(photo = photo, price = 2).canMake())
        assertFalse(remix.copy(photo = photo, price = null).canMake())
    }

    @Test fun `from a listing, the idea alone isn't enough`() {
        assertEquals(MakeAction.WAIT, remix.copy(photo = null).action)
        assertEquals(MakeAction.MAKE, remix.copy(photo = photo).action)
        assertEquals("Add a photo first", makeButtonText(remix.copy(photo = null)))
        assertEquals("Make scene \u00b7 1 credit", makeButtonText(remix.copy(photo = photo)))
        // Signing in still comes first
        assertEquals("Sign in with Google", makeButtonText(remix.copy(photo = null, signedIn = false)))
    }

    @Test fun `words too short to draw from can't be paid for`() {
        assertFalse(ready.copy(description = "a").canMake())
        assertEquals(MakeAction.WAIT, ready.copy(description = "a").action)
        // A photo is a brief by itself
        assertTrue(ready.copy(description = "a", photo = photo).canMake())
        assertFalse(canMakeWithOurAi(listing.copy(idea = "a")))
    }

    @Test fun `a listing with no idea can't be made with Our AI`() {
        val noIdea = remix.copy(fromListing = listing.copy(idea = "  "), description = "  ", photo = photo)
        assertFalse(noIdea.canMake())
        assertEquals(MakeAction.WAIT, noIdea.action)
        assertEquals("Our AI can't make this one", makeButtonText(noIdea))
        assertFalse(canMakeWithOurAi(listing.copy(idea = "")))
        assertTrue(canMakeWithOurAi(listing))
    }

    @Test fun `a listing the server can't remake says to try Your AI`() {
        // Only a refusal that says no_idea is about the idea
        assertEquals(
            "Our AI can't remake this one. Try Your AI.",
            startProblem(startFailure("FAILED_PRECONDITION", mapOf("reason" to "no_idea")), "FAILED_PRECONDITION", fromListing = true).text,
        )
        // A changed price is still a changed price
        assertEquals(
            ProblemCopy(null, "It's 3 credits now. Tap Make to go on.", ProblemAction.MAKE),
            startProblem(StartFailure.PriceChanged(3), "FAILED_PRECONDITION", fromListing = true),
        )
        assertEquals(
            ProblemCopy(null, "Couldn't start. Try again.", ProblemAction.TRY_AGAIN),
            startProblem(StartFailure.Other, "FAILED_PRECONDITION", fromListing = false),
        )
    }

    @Test fun `another failed precondition from a listing is not about the idea`() {
        // Our AI isn't available, or the photo isn't uploaded yet: no details, or another reason
        for (details in listOf(null, mapOf("reason" to "photo"), mapOf("other" to "no_idea"))) {
            val text = startProblem(startFailure("FAILED_PRECONDITION", details), "FAILED_PRECONDITION", fromListing = true).text
            assertEquals("Couldn't start. Try again.", text)
        }
    }

    @Test fun `nothing can be made while the listing loads`() {
        val loading = ready.copy(listingId = listing.id, listingLoading = true, photo = photo)
        assertFalse(loading.canMake())
        assertEquals(MakeAction.WAIT, loading.action)
    }

    @Test fun `a listing that couldn't load leaves the normal composer`() {
        val failed = ready.copy(listingId = listing.id, listingProblem = "Connect, then try again.")
        assertTrue(failed.canMake())
    }

    @Test fun `frames start at the server's stop nearest the listing`() {
        assertEquals(20, nearestStop(listOf(10, 20, 30), 24))
        assertEquals(30, nearestStop(listOf(10, 20, 30), 64))
        assertEquals(10, nearestStop(listOf(10, 20, 30), 1))
        // A tie takes the smaller, cheaper count
        assertEquals(10, nearestStop(listOf(10, 20, 30), 15))
        assertEquals(20, nearestStop(listOf(30, 20, 10), 20))
        assertNull(nearestStop(emptyList(), 24))
    }

    @Test fun `the market's lines when a listing can't be had`() {
        assertEquals("This scene left the market.", listingProblem(null))
        assertEquals("This scene left the market.", listingProblem(MarketError.Gone))
        assertEquals("Connect, then try again.", listingProblem(MarketError.Offline))
        assertEquals("Connect, then try again.", listingProblem(MarketError.Refused))
    }

    @Test fun `a listing taken out before the start says so`() {
        assertEquals("This scene left the market.", startProblem(StartFailure.Other, "NOT_FOUND", fromListing = true).text)
        assertEquals("Couldn't start. Try again.", startProblem(StartFailure.Other, "NOT_FOUND", fromListing = false).text)
        assertEquals(
            ProblemCopy("Out of credits", "Get more to make this scene.", ProblemAction.GET_CREDITS),
            startProblem(StartFailure.NoCredits, "RESOURCE_EXHAUSTED", fromListing = true),
        )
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
        val failed = ready.copy(job = job("failed", error = "Something went wrong making the scene", refunded = true))
        assertEquals(MakePhase.Compose, failed.phase)
        assertEquals(JobFailure("Your scene couldn't be made", "Your credits are back.", refused = false), failed.failure)
        assertNull(ready.failure)
        assertNull(ready.copy(job = running).failure)
    }

    @Test fun `make it again pays only at the price on its button`() {
        val failed = ready.copy(job = job("failed", error = "Something went wrong making the scene", refunded = true))
        assertTrue(failed.againStarts())
        assertEquals("Make it again \u00b7 1 credit", againLabel(failed))
        assertEquals("Make it again \u00b7 3 credits", againLabel(failed.copy(price = 3, credits = 5)))
        // No price yet, or too few credits: the button says no price and starts nothing
        assertFalse(failed.copy(price = null).againStarts())
        assertEquals("Make it again", againLabel(failed.copy(price = null)))
        assertFalse(failed.copy(credits = 0).againStarts())
        // Picked up after a restart, the composer is empty: it is only filled, and the person taps Make
        val empty = failed.copy(description = "", photo = null)
        assertFalse(empty.againStarts())
        assertEquals("Make it again", againLabel(empty))
    }

    @Test fun `a failed job knows it was Make it mine, even picked up again`() {
        val failed = ready.copy(job = job("failed"))
        assertFalse(failed.failureFromListing)
        assertTrue(failed.copy(job = job("failed").copy(fromListing = "L1")).failureFromListing)
        assertTrue(failed.copy(listingId = "L1").failureFromListing)
    }

    @Test fun buttonText() {
        assertEquals("Sign in with Google", makeButtonText(ready.copy(signedIn = false)))
        assertEquals("Starting\u2026", makeButtonText(ready.copy(starting = true)))
        assertEquals("Getting the price\u2026", makeButtonText(ready.copy(price = null)))
        // The line under the frames says the price didn't load
        assertEquals("Make scene", makeButtonText(ready.copy(price = null, priceFailed = true)))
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
        assertEquals("Realistic \u00b7 20 frames \u00b7 2 credits", briefLine(KitStyle.PHOTO, 20, 2))
        assertEquals("Realistic \u00b7 20 frames", briefLine(KitStyle.PHOTO, 20, null))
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

    @Test fun `a free first scene says Free on its buttons`() {
        val free = ready.copy(price = 0, credits = 0, freeSceneFrames = 10)
        assertEquals(MakeAction.MAKE, free.action)
        assertEquals("Make scene \u00b7 Free", makeButtonText(free))
        assertEquals("Realistic \u00b7 10 frames \u00b7 Free", briefLine(KitStyle.PHOTO, 10, 0))
        val failed = free.copy(job = job("failed", error = "Something went wrong making the scene", refunded = true))
        assertEquals("Make it again \u00b7 Free", againLabel(failed))
    }

    @Test fun `the footer offers the free first scene until it is spent`() {
        val line = "First scene free \u00b7 up to 10 frames"
        assertEquals(line, footerLine(MakeState(freeSceneFrames = 10)))
        assertEquals(line, footerLine(ready.copy(credits = 0, freeSceneFrames = 10)))
        assertEquals(line, footerLine(ready.copy(credits = 0, freeSceneFrames = 10, freeSceneUsed = false)))
        assertEquals("You have 0 credits", footerLine(ready.copy(credits = 0, freeSceneFrames = 10, freeSceneUsed = true)))
        // Credits already bought: the balance, while the button says Free
        assertEquals("You have 5 credits", footerLine(ready.copy(credits = 5, freeSceneFrames = 10)))
        assertEquals("You have 0 credits", footerLine(ready.copy(credits = 0)))
        assertNull(footerLine(MakeState()))
    }

    @Test fun `the first frame count is the free one while the free scene is there`() {
        assertEquals(10, firstFrames(listOf(10, 20, 30), default = 20, freeFrames = 10))
        assertEquals(10, firstFrames(listOf(10, 20, 30), default = 20, freeFrames = 15))
        assertEquals(20, firstFrames(listOf(10, 20, 30), default = 20, freeFrames = 0))
        // Nothing offered fits in the free frames: the default, which pays only past them
        assertEquals(20, firstFrames(listOf(20, 30), default = 20, freeFrames = 10))
        // A listing's own count, unless the free scene is there
        assertEquals(30, firstFrames(listOf(10, 20, 30), default = 20, freeFrames = 0, listingFrames = 64))
        assertEquals(10, firstFrames(listOf(10, 20, 30), default = 20, freeFrames = 10, listingFrames = 64))
        assertEquals(10, firstFrames(listOf(10, 20, 30), default = null, freeFrames = 0))
        // Spent, or no free scene on offer: none left
        assertEquals(0, ready.copy(freeSceneFrames = 10, freeSceneUsed = true).freeSceneLeft)
        assertEquals(10, ready.copy(freeSceneFrames = 10).freeSceneLeft)
        assertEquals(0, ready.freeSceneLeft)
    }
}
