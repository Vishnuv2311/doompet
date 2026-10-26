package dev.vishnuv.realitycheck.reel

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelCounterTest {
    private val monday = LocalDate.of(2026, 10, 26)
    private val counter = ReelCounter()

    @Test fun `a new reel counts`() {
        assertTrue(counter.accept(monday, "ig", "reel A"))
    }

    @Test fun `the same reel counts once a day`() {
        counter.accept(monday, "ig", "reel A")
        assertFalse(counter.accept(monday, "ig", "reel A"))
    }

    @Test fun `the same reel counts again the next day`() {
        counter.accept(monday, "ig", "reel A")
        assertTrue(counter.accept(monday.plusDays(1), "ig", "reel A"))
    }

    @Test fun `equal fingerprints in different apps are different reels`() {
        counter.accept(monday, "ig", "reel A")
        assertTrue(counter.accept(monday, "yt", "reel A"))
    }

    @Test fun `memory is bounded, oldest reels are forgotten first`() {
        val small = ReelCounter(maxRemembered = 2)
        small.accept(monday, "ig", "A")
        small.accept(monday, "ig", "B")
        small.accept(monday, "ig", "C")
        assertTrue(small.accept(monday, "ig", "A"))
        assertFalse(small.accept(monday, "ig", "C"))
    }
}
