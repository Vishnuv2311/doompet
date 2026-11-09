package dev.vishnuv.realitycheck.widget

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
        assertFalse(f.dead)
    }

    @Test fun `at the limit the bar is empty and it says when it comes back`() {
        val f = face(50)
        assertTrue(f.dead)
        assertEquals("Back at midnight", f.health)
        assertEquals(0f, f.healthLeft)
    }

    @Test fun `the baby ends very sick, never dead`() {
        assertEquals("Baby is very sick.", widgetFace(30, 30, "Baby", true, "", ending = dev.vishnuv.realitycheck.ui.home.Ending.VERY_SICK).line)
        assertEquals("Cat didn't make it.", widgetFace(30, 30, "Cat", true, "").line)
        assertEquals(dev.vishnuv.realitycheck.ui.home.Ending.VERY_SICK, dev.vishnuv.realitycheck.ui.home.endingOf(dev.vishnuv.realitycheck.scene.SceneRef.BuiltIn("BABY")))
        assertEquals(dev.vishnuv.realitycheck.ui.home.Ending.DIES, dev.vishnuv.realitycheck.ui.home.endingOf(dev.vishnuv.realitycheck.scene.SceneRef.BuiltIn("CAT")))
    }

    @Test fun `not watching never says all good`() {
        assertEquals("I can't see your reels.", face(0, watching = false).line)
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
