package dev.vishnuv.realitycheck.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaysTest {

    @Test
    fun `startOfDay is idempotent and not after input`() {
        val now = 1_761_300_000_000L
        val start = startOfDay(now)
        assertTrue(start <= now)
        assertTrue(now - start < 86_400_000L)
        assertEquals(start, startOfDay(start))
    }
}
