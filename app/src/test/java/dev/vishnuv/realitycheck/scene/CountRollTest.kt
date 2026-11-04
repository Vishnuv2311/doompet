package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CountRollTest {
    private val r = CountRoll()

    @Test fun `set shows the number with no motion`() {
        r.set(12, 30); assertEquals(12, r.shown); assertFalse(r.rolling); assertEquals(1f, r.progress); assertEquals(1f, r.scale)
    }

    @Test fun `a landing rolls for 400 ms`() {
        r.set(12, 30); r.hit(13, 30); r.landed(13, 30, true, 1000)
        assertTrue(r.rolling); assertEquals(12, r.from); assertEquals(13, r.shown)
        r.advance(1200); assertTrue(r.progress in 0.01f..0.99f)
        r.advance(1400); assertFalse(r.rolling); assertEquals(1f, r.progress); assertEquals(1f, r.scale)
    }

    @Test fun `the bump peaks at 115 percent and never shrinks`() {
        r.set(1, 30); r.hit(2, 30); r.landed(2, 30, true, 0)
        var top = 0f
        for (t in 0..400L step 10) { r.advance(t); top = maxOf(top, r.scale); assertTrue(r.scale >= 1f) }
        assertEquals(BUMP_PEAK, top, 0.01f)
    }

    @Test fun `a landing with no motion just switches`() {
        r.set(1, 30); r.hit(2, 30); r.landed(2, 30, false, 0); assertEquals(2, r.shown); assertFalse(r.rolling)
    }

    @Test fun `a late landing can't lower the number`() {
        r.set(5, 30); r.hit(7, 30); r.landed(7, 30, false, 0); r.landed(6, 30, true, 10)
        assertEquals(7, r.shown); assertFalse(r.rolling)
    }

    @Test fun `a shot from yesterday can't raise a new day's count`() {
        r.set(40, 30); r.hit(1, 30); assertEquals(1, r.shown); assertEquals(0f, r.over)
        r.landed(40, 30, true, 10); assertEquals(1, r.shown); assertFalse(r.rolling)
    }

    @Test fun `the colours change from the limit on`() {
        r.set(29, 30); assertEquals(0f, r.over)
        r.set(30, 30); assertEquals(1f, r.over)
        r.set(31, 30); assertEquals(1f, r.over)
        r.set(31, 50); assertEquals(0f, r.over)
    }

    @Test fun `crossing the limit fades across the roll`() {
        r.set(29, 30); r.hit(30, 30); r.landed(30, 30, true, 0)
        r.advance(0); assertEquals(0f, r.over)
        r.advance(150); assertTrue(r.over in 0.01f..0.99f)
        r.advance(400); assertEquals(1f, r.over)
    }

    @Test fun `the capsule widens across the roll`() {
        r.set(9, 30); r.hit(10, 30); r.landed(10, 30, true, 0)
        r.advance(0); assertEquals(1f, r.digitsWide)
        r.advance(400); assertEquals(2f, r.digitsWide)
    }

    @Test fun `a frame time before the start doesn't run backwards`() {
        r.set(1, 30); r.hit(2, 30); r.landed(2, 30, true, 100); r.advance(90); assertEquals(0f, r.progress)
    }

    @Test fun `finish ends a roll`() {
        r.set(1, 30); r.hit(2, 30); r.landed(2, 30, true, 0); r.finish(); assertFalse(r.rolling); assertEquals(1f, r.progress)
    }

    @Test fun `digits read from the right`() {
        assertEquals(0, digitAt(0, 0)); assertEquals(-1, digitAt(0, 1))
        assertEquals(3, digitAt(123, 0)); assertEquals(1, digitAt(123, 2)); assertEquals(-1, digitAt(123, 3))
    }
}
