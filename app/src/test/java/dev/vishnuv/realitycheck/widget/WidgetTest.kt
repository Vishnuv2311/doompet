package dev.vishnuv.realitycheck.widget

import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.ui.home.endingOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTest {
    private fun face(count: Int, limit: Int = 50, watching: Boolean = true) = widgetFace(count, limit, "Baby", watching, "I can't see your reels.")

    @Test fun `the face matches Home`() {
        val f = face(18)
        assertEquals("Bit tense.", f.line)
        assertEquals("Health 32 of 50", f.health)
        assertEquals(32f / 50, f.healthLeft, 0.001f)
        assertEquals(18, f.watched)
        assertEquals(0.36f, f.watchedFraction, 0.001f)
        assertEquals(50, f.limit)
        assertFalse(f.dead)
    }

    @Test fun `at the limit the bar is empty and it says when it comes back`() {
        val f = face(50)
        assertTrue(f.dead)
        assertEquals("Back at midnight", f.health)
        assertEquals(0f, f.healthLeft)
    }

    @Test fun `the baby ends very sick, never dead`() {
        assertEquals("Baby is very sick.", widgetFace(30, 30, "Baby", true, "", Ending.VERY_SICK).line)
        assertEquals("Cat didn't make it.", widgetFace(30, 30, "Cat", true, "").line)
        assertEquals(Ending.VERY_SICK, endingOf(SceneRef.BuiltIn("BABY")))
        assertEquals(Ending.DIES, endingOf(SceneRef.BuiltIn("CAT")))
        assertEquals(Ending.DIES, endingOf(SceneRef.BuiltIn("CAR")))
    }

    @Test fun `the scenes from tools scenes end hurt, never dead`() {
        assertEquals("Fox isn't okay.", widgetFace(30, 30, "Fox", true, "", Ending.HURT).line)
        assertEquals(Ending.HURT, endingOf(SceneRef.BuiltIn("DUCKLING")))
        assertEquals(Ending.HURT, endingOf(SceneRef.BuiltIn("WET_CAT")))
        assertEquals(Ending.DIES, endingOf(SceneRef.Installed("abc")))
    }

    @Test fun `not watching never says all good`() {
        assertEquals("I can't see your reels.", face(0, watching = false).line)
    }

    @Test fun `watched count continues past the limit while the ring caps and resets with the day`() {
        assertEquals(70, face(70).watched)
        assertEquals(1f, face(70).watchedFraction)
        assertEquals(50, face(50).watched)
        assertEquals(1f, face(50).watchedFraction)
        assertEquals(0, face(0).watched)
        assertEquals(0f, face(0).watchedFraction)
        assertEquals(1, face(0, limit = 0).limit)
        assertEquals(0f, face(18, watching = false).watchedFraction)
    }

    @Test fun `over limit color starts after the limit and clears when tracking stops or the day resets`() {
        assertFalse(face(49).overLimit)
        assertFalse(face(50).overLimit)
        assertTrue(face(51).overLimit)
        assertFalse(face(51, watching = false).overLimit)
        assertFalse(face(0).overLimit)
        assertFalse(face(51, limit = 60).overLimit)
    }

    @Test fun `crossing beyond the limit refreshes color without waiting for the numeric throttle`() {
        val pace = WidgetPace()
        pace.drawn(stage = 5, nowMs = 0, overLimit = false)
        assertEquals(WidgetPace.Do.Now, pace.onCount(5, 1_000, overLimit = true))
        pace.drawn(stage = 5, nowMs = 1_000, overLimit = true)
        assertEquals(WidgetPace.Do.At(61_000), pace.onCount(5, 2_000, overLimit = true))
        assertEquals(WidgetPace.Do.Now, pace.onCount(5, 3_000, overLimit = false))
    }

    @Test fun `the dial bitmap stays small on every screen density`() {
        for (density in listOf(0.75f, 1f, 1.5f, 2f, 2.625f, 3f, 3.5f, 4f)) {
            val px = dialPx(density)
            assertTrue("dial at $density is $px px", px in DIAL_DP..DIAL_MAX_PX)
            // ARGB_8888: under 340 KB, well inside the binder's 1 MB with the pet's badge
            assertTrue("dial at $density is ${px * px * 4} bytes", px * px * 4 <= 340 * 1024)
        }
        assertEquals(224, dialPx(2f))
        assertEquals(DIAL_MAX_PX, dialPx(3.5f))
    }

    @Test fun `a new stage draws at once, numbers at most once a minute, ending on the last count`() {
        val pace = WidgetPace(gapMs = 60_000)
        assertEquals(WidgetPace.Do.Now, pace.onCount(stage = 0, nowMs = 0))
        // Same stage soon after: once, at the end of the gap
        assertEquals(WidgetPace.Do.At(60_000), pace.onCount(0, 5_000))
        assertEquals(WidgetPace.Do.Nothing, pace.onCount(0, 9_000))
        // A stage change doesn't wait
        assertEquals(WidgetPace.Do.Now, pace.onCount(1, 10_000))
        // After the gap, at once again
        assertEquals(WidgetPace.Do.Now, pace.onCount(1, 80_000))
    }
}
