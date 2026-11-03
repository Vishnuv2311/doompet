package dev.vishnuv.realitycheck.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoStageTest {
    @Test
    fun demoNeverKills() {
        assertEquals(29, demoCount(50, 30))
        assertEquals(3, demoCount(3, 30))
        assertEquals(0, demoCount(5, 1))
    }

    @Test
    fun throwStopsBeforeTheEnd() {
        assertTrue(canThrow(28, 30))
        assertFalse(canThrow(29, 30))
    }

    // Whatever the throws and the limit, the demo count stays under the limit (the pet isn't dead) and
    // can't go below 0
    @Test
    fun noDeathBeforeARealReel() {
        for (limit in 0..40) {
            for (throws in -2..60) {
                val n = demoCount(throws, limit)
                assertTrue("limit $limit, throws $throws: $n", n >= 0 && n < limit.coerceAtLeast(1))
            }
        }
    }

    // A throw the pill allows always lands on a new count
    @Test
    fun everyAllowedThrowCounts() {
        for (limit in 1..40) {
            for (throws in 0..60) {
                if (canThrow(throws, limit)) assertEquals(demoCount(throws, limit) + 1, demoCount(throws + 1, limit))
            }
        }
    }
}
