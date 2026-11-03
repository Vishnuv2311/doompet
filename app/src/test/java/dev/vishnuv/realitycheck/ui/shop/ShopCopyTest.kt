package dev.vishnuv.realitycheck.ui.shop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopCopyTest {
    @Test fun titles() {
        assertEquals("You need 2 credits, you have 1.", shopTitle(2, 1))
        assertEquals("You need 1 credit, you have 0.", shopTitle(1, 0))
        assertEquals("Buy credits", shopTitle(null, 9))
    }

    @Test fun lines() {
        assertEquals("One-time packs through Google Play. No subscription.", shopLine(2, 1))
        assertEquals("You have 9 credits. Our AI scenes cost credits; making one with your own AI is free.", shopLine(null, 9))
        assertEquals("You have 1 credit. Our AI scenes cost credits; making one with your own AI is free.", shopLine(null, 1))
        assertEquals("Our AI scenes cost credits; making one with your own AI is free.", shopLine(null, null))
    }

    @Test fun routes() {
        assertEquals("Make it with 10 frames" to "1 credit, which you have", routeText(FreeRoute.FewerFrames(10, 1)))
        assertEquals("Make it with 20 frames" to "2 credits, which you have", routeText(FreeRoute.FewerFrames(20, 2)))
        assertEquals("Make it free with your own AI" to "ChatGPT, Gemini or any AI that draws", routeText(FreeRoute.YourAi))
    }

    @Test fun closesOnceCovered() {
        assertFalse(shouldClose(2, 1)); assertTrue(shouldClose(2, 2)); assertFalse(shouldClose(2, null)); assertFalse(shouldClose(null, 9))
    }

    // The balance is unknown until the account answers; the title says what is needed and not a guess at what is held
    @Test fun unknownBalance() {
        assertEquals("You need 2 credits.", shopTitle(2, null))
        assertTrue(shouldClose(2, 3))
    }
}
