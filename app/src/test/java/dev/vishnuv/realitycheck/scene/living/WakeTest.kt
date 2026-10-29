package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeTest {
    private fun asleep() = Wake(SleepSpec(Start.ASLEEP, dozesOff = true), hurtFrom = 0.5f).also { it.start(0, 10) }

    // Steps the clock in 50 ms frames, like the overlay's frame clock would
    private fun Wake.run(from: Long, to: Long, count: Int, limit: Int = 10, final: Boolean = false) {
        var t = from
        while (t < to) { t += 50; step(t, 50, count, limit, final) }
    }

    @Test fun `a sleeping victim starts asleep with Zzz`() {
        val w = asleep()
        assertEquals(0f, w.level)
        assertTrue(w.showsZzz())
    }

    @Test fun `asleep it does not brace for a throw`() {
        assertFalse(asleep().braces(flying = true, afraid = true))
    }

    @Test fun `a hit wakes it at once`() {
        val w = asleep()
        assertTrue(w.onHit(1000))
        assertEquals(1f, w.level)
        assertFalse(w.showsZzz())
        assertEquals(1000L, w.wokeAt)
    }

    @Test fun `it dozes off again after a while`() {
        val w = asleep()
        w.onHit(1000)
        w.run(1000, 4200, 1)
        assertTrue("level ${w.level}", w.level in 0.40f..0.52f)
        w.run(4200, 5400, 1)
        assertEquals(0f, w.level)
        assertTrue(w.showsZzz())
    }

    @Test fun `awake again it braces for the next throw`() {
        val w = asleep()
        w.onHit(1000)
        assertTrue(w.braces(flying = true, afraid = true))
        assertFalse(w.braces(flying = true, afraid = false))
    }

    @Test fun `from hurt_from it stays awake`() {
        val w = asleep()
        w.onHit(1000)
        w.run(1000, 7000, 5)
        assertEquals(1f, w.level)
    }

    @Test fun `the final never dozes`() {
        val w = asleep()
        w.onHit(1000)
        w.run(1000, 7000, 1, final = true)
        assertEquals(1f, w.level)
    }

    @Test fun `an awake recipe is always awake`() {
        val w = Wake(SleepSpec(Start.AWAKE), 0.5f).also { it.start(0, 10) }
        assertEquals(1f, w.level)
        assertFalse(w.onHit(1000))
        assertFalse(w.showsZzz())
    }

    @Test fun `restarted mid-day past hurt_from it starts awake`() {
        val w = Wake(SleepSpec(Start.ASLEEP), 0.5f).also { it.start(6, 10) }
        assertEquals(1f, w.level)
    }

    @Test fun `restarted mid-day before hurt_from it is back asleep`() {
        val w = Wake(SleepSpec(Start.ASLEEP), 0.5f).also { it.start(3, 10) }
        assertEquals(0f, w.level)
    }
}
