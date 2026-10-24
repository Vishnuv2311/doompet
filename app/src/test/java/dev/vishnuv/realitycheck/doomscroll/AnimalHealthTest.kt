package dev.vishnuv.realitycheck.doomscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimalHealthTest {

    private val today = 2_000_000L
    private val yesterday = today - 86_400_000L

    private fun state(count: Int, limit: Int = 30, diedOnDay: Long? = null) =
        AnimalHealth.state(count, limit, diedOnDay, today)

    @Test
    fun `zero count is stage 0`() {
        assertEquals(AnimalState(stage = 0, dead = false), state(0))
    }

    @Test
    fun `stage bands for limit 30`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 4), listOf(5, 6, 12, 18, 24, 29).map { state(it).stage })
        assertTrue(listOf(5, 6, 12, 18, 24, 29).none { state(it).dead })
    }

    @Test
    fun `count at limit is dead`() {
        assertTrue(state(30).dead)
    }

    @Test
    fun `raising limit after death stays dead`() {
        assertTrue(state(count = 30, limit = 60, diedOnDay = today).dead)
    }

    @Test
    fun `lowering limit below count kills`() {
        assertTrue(state(count = 20, limit = 10).dead)
        assertTrue(AnimalHealth.shouldRecordDeath(count = 20, limit = 10, diedOnDay = null, today = today))
    }

    @Test
    fun `dead persists when count reloads`() {
        assertTrue(state(count = 0, diedOnDay = today).dead)
    }

    @Test
    fun `death from yesterday does not carry over`() {
        assertEquals(AnimalState(stage = 0, dead = false), state(count = 0, diedOnDay = yesterday))
    }

    @Test
    fun `shouldRecordDeath false once recorded`() {
        assertFalse(AnimalHealth.shouldRecordDeath(count = 40, limit = 30, diedOnDay = today, today = today))
    }

    @Test
    fun `shouldRecordDeath false while alive`() {
        assertFalse(AnimalHealth.shouldRecordDeath(count = 29, limit = 30, diedOnDay = null, today = today))
    }
}
