package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelCounterTest {

    private val day1 = 1_000_000L
    private val day2 = day1 + 86_400_000L
    private val yt = "com.google.android.youtube"
    private val a = Detection.Reel("a")
    private val b = Detection.Reel("b")

    @Test
    fun `first reel counts`() {
        assertTrue(ReelCounter().onDetection(yt, a, day1))
    }

    @Test
    fun `same reel across many evaluations counts once`() {
        val counter = ReelCounter()
        assertEquals(1, (1..20).count { counter.onDetection(yt, a, day1) })
    }

    @Test
    fun `swipe back to seen reel does not count`() {
        val counter = ReelCounter()
        assertEquals(listOf(true, true, false), listOf(a, b, a).map { counter.onDetection(yt, it, day1) })
    }

    @Test
    fun `same fingerprint in different apps counts separately`() {
        val counter = ReelCounter()
        assertTrue(counter.onDetection(yt, a, day1))
        assertTrue(counter.onDetection("com.instagram.android", a, day1))
    }

    @Test
    fun `unknown never counts`() {
        val counter = ReelCounter()
        assertFalse(counter.onDetection(yt, Detection.ReelScreenUnknown, day1))
        assertFalse(counter.onDetection(yt, Detection.NotReelScreen, day1))
    }

    @Test
    fun `leaving the feed and returning to the same reel does not count`() {
        val counter = ReelCounter()
        counter.onDetection(yt, a, day1)
        counter.onDetection(yt, Detection.NotReelScreen, day1)
        assertFalse(counter.onDetection(yt, a, day1))
    }

    @Test
    fun `new day resets seen set`() {
        val counter = ReelCounter()
        assertTrue(counter.onDetection(yt, a, day1))
        assertTrue(counter.onDetection(yt, a, day2))
    }
}
