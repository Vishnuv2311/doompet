package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopTest {
    @Test fun `a failed redeem is tried a few times, waiting longer each time`() {
        val waits = (0..5).map { redeemRetryDelayMs(it) }
        assertEquals(listOf(5_000L, 20_000L, 60_000L, null, null, null), waits)
    }

    @Test fun `only failures that can pass are tried again`() {
        listOf(null, "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN").forEach { assertTrue("$it", redeemRetryable(it)) }
        listOf("INVALID_ARGUMENT", "PERMISSION_DENIED", "FAILED_PRECONDITION", "UNAUTHENTICATED").forEach { assertFalse(it, redeemRetryable(it)) }
    }

    // Opening the shop wakes the server once, then not again for a few minutes
    @Test fun `the server is woken at most every few minutes`() {
        assertTrue(warmDue(null, 1_000L))
        assertFalse(warmDue(1_000L, 1_000L + WARM_EVERY_MS - 1))
        assertTrue(warmDue(1_000L, 1_000L + WARM_EVERY_MS))
    }

    // BUG-43: A bought a pack, its redeem didn't finish, then B signed in on the same phone
    @Test fun `another account's purchase isn't redeemed here`() {
        val a = Shop.accountTag("a")
        assertTrue(mayRedeem(a, "a"))
        assertFalse(mayRedeem(a, "b"))
        assertFalse(mayRedeem(a, null))
        // Untagged: left to the server, as before
        assertTrue(mayRedeem(null, "b"))
    }

    @Test fun `with only another account's purchase waiting, nothing says credits are on the way`() {
        assertEquals(null, noteWithoutOthers(ShopNote.Redeem))
        assertEquals(ShopNote.Adding("credits_5"), noteWithoutOthers(ShopNote.Adding("credits_5")))
        assertEquals(ShopNote.Pending, noteWithoutOthers(ShopNote.Pending))
    }

    // The same vector is checked on the server (functions/src/test/tags.test.ts)
    @Test fun `account tag matches the server`() {
        assertEquals("904be4aa3b30ce5a080d479ef800c14229f363525c8954cfc92f94a0ceb94d6a", Shop.accountTag("abc"))
    }
}
