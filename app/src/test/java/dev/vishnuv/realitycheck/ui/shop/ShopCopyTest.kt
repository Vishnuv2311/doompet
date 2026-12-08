package dev.vishnuv.realitycheck.ui.shop

import com.android.billingclient.api.BillingClient.BillingResponseCode
import dev.vishnuv.realitycheck.cloud.ShopNote
import dev.vishnuv.realitycheck.cloud.clearAdding
import dev.vishnuv.realitycheck.cloud.noteAfterAnswer
import dev.vishnuv.realitycheck.cloud.noteAfterClose
import dev.vishnuv.realitycheck.cloud.purchaseNote
import dev.vishnuv.realitycheck.util.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopCopyTest {
    @Test fun titles() {
        assertEquals("You need 2 credits, you have 1.", english(shopTitle(2, 1)))
        assertEquals("You need 1 credit, you have 0.", english(shopTitle(1, 0)))
        assertEquals("Buy credits", english(shopTitle(null, 9)))
    }

    @Test fun lines() {
        assertEquals("One-time packs through Google Play. No subscription.", english(shopLine(2, 1)))
        assertEquals("You have 9 credits. Our AI scenes cost credits; making one with your own AI is free.", english(shopLine(null, 9)))
        assertEquals("You have 1 credit. Our AI scenes cost credits; making one with your own AI is free.", english(shopLine(null, 1)))
        assertEquals("Our AI scenes cost credits; making one with your own AI is free.", english(shopLine(null, null)))
    }

    @Test fun routes() {
        assertEquals("Make it with 10 frames" to "1 credit, which you have", routeText(FreeRoute.FewerFrames(10, 1)).let { english(it.first) to english(it.second) })
        assertEquals("Make it with 20 frames" to "2 credits, which you have", routeText(FreeRoute.FewerFrames(20, 2)).let { english(it.first) to english(it.second) })
        assertEquals("Make it with 10 frames" to "Free", routeText(FreeRoute.FewerFrames(10, 0)).let { english(it.first) to english(it.second) })
        assertEquals("Make it free with your own AI" to "ChatGPT, Gemini or any AI that draws", routeText(FreeRoute.YourAi).let { english(it.first) to english(it.second) })
    }

    // The balance is unknown until the account answers; the title says what is needed and not a guess at what is held
    @Test fun unknownBalance() {
        assertEquals("You need 2 credits.", english(shopTitle(2, null)))
    }

    @Test fun beforeAnyPurchase() {
        assertEquals(ShopView(false, null, null, null, true, null), shopView(null, 9, null, canGo = false))
        assertEquals(ShopView(false, null, null, null, true, null), shopView(2, 1, ShopNote.Redeem, canGo = false))
    }

    @Test fun addingLocksPrices() {
        assertEquals(ShopView(false, null, "credits_5", null, false, null), shopView(null, 9, ShopNote.Adding("credits_5"), canGo = false))
    }

    @Test fun addedFromSettings() {
        assertEquals(ShopView(true, 5, null, "credits_5", true, ShopButton.DONE, balance = 14), shopView(null, 14, ShopNote.Added(5, "credits_5"), canGo = false))
    }

    @Test fun addedFromMakeGoes() {
        assertEquals(ShopView(true, 5, null, "credits_5", true, ShopButton.GO, balance = 6), shopView(2, 6, ShopNote.Added(5, "credits_5"), canGo = true))
    }

    // The account's balance can lag the grant; the server's answer says what the balance is now
    @Test fun staleBalanceUsesServers() {
        val view = shopView(12, 10, ShopNote.Added(5, "credits_5", balance = 15), canGo = true)
        assertEquals(ShopView(true, 5, null, "credits_5", true, ShopButton.GO, balance = 15), view)
        assertEquals(10, view.from)
        assertEquals(14, shopView(null, 9, ShopNote.Added(5, "credits_5", balance = 14), canGo = false).balance)
        // A newer live balance (another purchase since) wins
        assertEquals(20, shopView(null, 20, ShopNote.Added(5, "credits_5", balance = 14), canGo = false).balance)
    }

    // Covered without a purchase (the balance loaded late, a refund came): a way forward, not buy buttons alone
    @Test fun coveredWithoutPurchase() {
        assertEquals(ShopView(false, null, null, null, true, ShopButton.GO), shopView(2, 30, null, canGo = true))
        assertEquals(ShopButton.DONE, shopView(2, 30, ShopNote.Redeem, canGo = false).button)
    }

    // "Or without buying" goes only once a purchase covered the price; still short, fewer frames may fit now
    @Test fun routesStayWhileShort() {
        assertTrue(showsRoutes(shopView(12, 10, ShopNote.Added(5, "credits_5", balance = 10), canGo = true)))
        assertFalse(showsRoutes(shopView(2, 6, ShopNote.Added(5, "credits_5"), canGo = true)))
        assertTrue(showsRoutes(shopView(2, 1, null, canGo = false)))
    }

    // Closing the sheet (or turning the phone) while adding keeps the spinner for the next open; anything else goes
    @Test fun closingKeepsOnlyAdding() {
        assertEquals(ShopNote.Adding("credits_5"), noteAfterClose(ShopNote.Adding("credits_5")))
        assertNull(noteAfterClose(ShopNote.Added(5, "credits_5")))
        assertNull(noteAfterClose(ShopNote.Redeem))
        assertNull(noteAfterClose(null))
    }

    @Test fun coveredButNoGo() {
        assertEquals(ShopButton.DONE, shopView(2, 6, ShopNote.Added(5, "credits_5"), canGo = false).button)
    }

    @Test fun boughtTooLittle() {
        assertEquals(ShopView(false, null, null, null, true, ShopButton.DONE, balance = 10), shopView(12, 10, ShopNote.Added(5, "credits_5"), canGo = true))
        // The title says the server's newer balance, not the account's stale one
        assertEquals(11, shopView(12, 8, ShopNote.Added(3, "credits_5", balance = 11), canGo = true).balance)
    }

    // The account hasn't answered yet: no number is guessed
    @Test fun addedWithUnknownBalanceKeepsTitle() {
        assertFalse(shopView(null, null, ShopNote.Added(5, "credits_5"), canGo = false).bigBalance)
    }

    @Test fun notes() {
        assertEquals("Added 5 credits", english(shopNoteText(ShopNote.Added(5, "credits_5"))))
        assertEquals("Adding your credits…", english(shopNoteText(ShopNote.Adding("credits_5"))))
        assertEquals("Sign in to buy credits.", english(shopNoteText(ShopNote.SignIn)))
        assertEquals("Couldn't sign in.", english(shopNoteText(ShopNote.SignInFailed)))
        assertEquals("Paid. Credits on the way.", english(shopNoteText(ShopNote.Redeem)))
        assertEquals("Payment pending. Credits come when it clears.", english(shopNoteText(ShopNote.Pending)))
        assertEquals("Payment didn't go through.", english(shopNoteText(ShopNote.Failed)))
        assertFalse(isProblem(ShopNote.Added(5, "credits_5")))
        assertFalse(isProblem(ShopNote.Adding("credits_5")))
        assertTrue(isProblem(ShopNote.Failed))
    }

    @Test fun noteActions() {
        assertEquals(ShopNoteAction.SIGN_IN, shopNoteAction(ShopNote.SignIn))
        assertEquals(ShopNoteAction.SIGN_IN, shopNoteAction(ShopNote.SignInFailed))
        assertEquals(ShopNoteAction.BUY_AGAIN, shopNoteAction(ShopNote.Failed))
        assertNull(shopNoteAction(ShopNote.Pending))
        assertNull(shopNoteAction(ShopNote.Redeem))
        assertNull(shopNoteAction(ShopNote.Added(5, "credits_5")))
        assertNull(shopNoteAction(ShopNote.Adding("credits_5")))
    }

    // What Play's answer shows: a plain purchase says it is adding (the grant then says Added); cancelling says nothing
    @Test fun purchaseAnswers() {
        assertEquals(ShopNote.Adding("credits_5"), purchaseNote(BillingResponseCode.OK, anyPending = false, bought = "credits_5"))
        assertNull(purchaseNote(BillingResponseCode.OK, anyPending = false, bought = null))
        assertEquals(ShopNote.Pending, purchaseNote(BillingResponseCode.OK, anyPending = true, bought = "credits_5"))
        assertNull(purchaseNote(BillingResponseCode.USER_CANCELED, anyPending = false, bought = null))
        assertEquals(ShopNote.Redeem, purchaseNote(BillingResponseCode.ITEM_ALREADY_OWNED, anyPending = false, bought = null))
        listOf(BillingResponseCode.ERROR, BillingResponseCode.NETWORK_ERROR, BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.BILLING_UNAVAILABLE)
            .forEach { assertEquals(ShopNote.Failed, purchaseNote(it, anyPending = false, bought = null)) }
    }

    // A redeem that ends without a result takes its own spinner away, and nothing else
    @Test fun addingClearsOnlyItsOwn() {
        assertNull(clearAdding(ShopNote.Adding("credits_5"), "credits_5"))
        assertEquals(ShopNote.Adding("credits_15"), clearAdding(ShopNote.Adding("credits_15"), "credits_5"))
        assertEquals(ShopNote.Added(5, "credits_5"), clearAdding(ShopNote.Added(5, "credits_5"), "credits_5"))
        assertNull(clearAdding(null, "credits_5"))
    }

    // A try that works after "Paid. Credits on the way." ends that note, also when the server had already added the
    // credits on the try whose answer was lost (it then answers 0)
    @Test fun anAnswerEndsCreditsOnTheWay() {
        assertNull(noteAfterAnswer(ShopNote.Redeem, granted = 0, productId = "credits_5", balance = 14))
        assertEquals(ShopNote.Added(5, "credits_5", 14), noteAfterAnswer(ShopNote.Redeem, 5, "credits_5", 14))
        assertEquals(ShopNote.Added(5, "credits_5", 14), noteAfterAnswer(ShopNote.Adding("credits_5"), 5, "credits_5", 14))
        // Granted before, nothing was said: the spinner is clearAdding's to take away, and other notes stay
        assertEquals(ShopNote.Adding("credits_5"), noteAfterAnswer(ShopNote.Adding("credits_5"), 0, "credits_5", 14))
        assertEquals(ShopNote.Failed, noteAfterAnswer(ShopNote.Failed, 0, "credits_5", null))
        assertNull(noteAfterAnswer(null, 0, "credits_5", null))
    }
}
