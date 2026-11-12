package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountCreditsTest {
    @Test fun `the credits listener waits longer after each failure, up to 30 s`() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L), (0..7).map(::creditsRetryDelayMs))
        assertEquals(30_000L, creditsRetryDelayMs(1_000))
    }
}
