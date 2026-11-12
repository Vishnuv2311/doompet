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

    // The same vector is checked on the server (functions/src/test/tags.test.ts)
    @Test fun `account tag matches the server`() {
        assertEquals("904be4aa3b30ce5a080d479ef800c14229f363525c8954cfc92f94a0ceb94d6a", Shop.accountTag("abc"))
    }
}
