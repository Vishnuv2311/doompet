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

    @Test
    fun `pinch scales the animal within bounds`() {
        assertEquals(168f, scaledAnimalSize(112f, 1.5f), 0.01f)
        assertEquals(MAX_ANIMAL_DP.toFloat(), scaledAnimalSize(200f, 3f), 0.01f)
        assertEquals(MIN_ANIMAL_DP.toFloat(), scaledAnimalSize(80f, 0.2f), 0.01f)
    }

    @Test
    fun `bubble sits centred above the animal`() {
        // animal at (100, 600), 300px; bubble 120x80; screen 1080 wide
        assertEquals(190 to 520, bubblePosition(100, 600, 300, 120, 80, 1080))
    }

    @Test
    fun `bubble flips below when the animal is at the top`() {
        assertEquals(190 to 330, bubblePosition(100, 30, 300, 120, 80, 1080))
    }

    @Test
    fun `bubble stays on screen at the edges`() {
        assertEquals(0 to 520, bubblePosition(-100, 600, 150, 120, 80, 1080))
        assertEquals(960 to 520, bubblePosition(1000, 600, 150, 120, 80, 1080))
    }
}
