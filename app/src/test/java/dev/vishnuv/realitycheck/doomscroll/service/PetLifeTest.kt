package dev.vishnuv.realitycheck.doomscroll.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PetLifeTest {

    private val alive = (0..4).map { requireNotNull(lifeStyle(it, dead = false)) }

    @Test
    fun `a dead pet is completely still`() {
        assertNull(lifeStyle(4, dead = true))
    }

    @Test
    fun `energy drains as health falls`() {
        alive.zipWithNext().forEach { (a, b) ->
            assertTrue(b.breathAmount < a.breathAmount)
            assertTrue(b.breathPeriodMs > a.breathPeriodMs)
            assertTrue(b.swayDegrees < a.swayDegrees)
            assertTrue(b.pauseMs.first > a.pauseMs.first)
        }
    }

    @Test
    fun `only a healthy pet is playful`() {
        assertTrue(LifeAction.HOP in alive[0].actions)
        assertTrue(alive.drop(2).none { LifeAction.HOP in it.actions || LifeAction.WIGGLE in it.actions })
        assertFalse(LifeAction.TURN in alive[4].actions)
    }

    @Test
    fun `a hop stays inside the window`() {
        assertTrue(HOP_HEIGHT <= 0.05f)
    }
}
