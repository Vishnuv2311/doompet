package dev.vishnuv.realitycheck.doomscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimalHealthTest {

    private val today = 2_000_000L
    private val yesterday = today - 86_400_000L

    private fun state(damage: Int, limit: Int = 30, diedOnDay: Long? = null) =
        AnimalHealth.state(damage, limit, diedOnDay, today)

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
    fun `damage at limit is dead`() {
        assertTrue(state(30).dead)
    }

    @Test
    fun `raising limit after death stays dead`() {
        assertTrue(state(damage = 30, limit = 60, diedOnDay = today).dead)
    }

    @Test
    fun `lowering limit below count kills`() {
        assertTrue(state(damage = 20, limit = 10).dead)
        assertTrue(AnimalHealth.shouldRecordDeath(damage = 20, limit = 10, diedOnDay = null, today = today))
    }

    @Test
    fun `dead persists when damage reloads`() {
        assertTrue(state(damage = 0, diedOnDay = today).dead)
    }

    @Test
    fun `death from yesterday does not carry over`() {
        assertEquals(AnimalState(stage = 0, dead = false), state(damage = 0, diedOnDay = yesterday))
    }

    @Test
    fun `shouldRecordDeath false once recorded`() {
        assertFalse(AnimalHealth.shouldRecordDeath(damage = 40, limit = 30, diedOnDay = today, today = today))
    }

    @Test
    fun `shouldRecordDeath false while alive`() {
        assertFalse(AnimalHealth.shouldRecordDeath(damage = 29, limit = 30, diedOnDay = null, today = today))
    }
}
