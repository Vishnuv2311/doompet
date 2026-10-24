package dev.vishnuv.realitycheck.doomscroll.service

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayReactionsTest {

    @Test
    fun `alive animal flinches`() {
        assertEquals(Reaction.HIT, reactionFor(justDied = false, wasDead = false))
    }

    @Test
    fun `limit reached plays death`() {
        assertEquals(Reaction.DEATH, reactionFor(justDied = true, wasDead = false))
    }

    @Test
    fun `already dead animal only jolts and never revives`() {
        assertEquals(Reaction.JOLT, reactionFor(justDied = false, wasDead = true))
    }

    @Test
    fun `arrow rotation points at target`() {
        assertEquals(0f, arrowRotationDegrees(100f, 500f, 100f, 100f), 0.01f)
        assertEquals(90f, arrowRotationDegrees(100f, 100f, 400f, 100f), 0.01f)
        assertEquals(-45f, arrowRotationDegrees(500f, 500f, 400f, 400f), 0.01f)
    }
}
