package dev.vishnuv.realitycheck.doomscroll.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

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

    @Test
    fun `homing path starts at launch and ends on target`() {
        val path = HomingPath(fromX = 0f, fromY = 1000f, ctrlX = 600f, ctrlY = 900f, toX = 300f, toY = 200f)
        assertEquals(0f to 1000f, path.point(0f))
        assertEquals(300f to 200f, path.point(1f))
    }

    @Test
    fun `arrow at impact faces along the final approach`() {
        val path = HomingPath(fromX = 0f, fromY = 1000f, ctrlX = 300f, ctrlY = 1000f, toX = 300f, toY = 200f)
        // last leg goes straight up from the control point to the target
        assertEquals(0f, path.rotation(1f), 0.5f)
        // first leg heads right towards the control point
        assertEquals(90f, path.rotation(0f), 0.5f)
    }

    @Test
    fun `random launches come from the bottom or the sides and always curve`() {
        val random = Random(7)
        repeat(200) {
            val path = HomingPath.random(random, screenW = 1080, screenH = 2400, toX = 200f, toY = 900f)
            val onSide = path.fromX <= 0f || path.fromX >= 1080f
            val onBottom = path.fromY >= 2400f
            assertTrue("launch ($path) must be off an edge", onSide || onBottom)
            if (onSide) assertTrue(path.fromY >= 2400 * 0.45f)
            // control point is pushed off the straight line, so the flight bends
            val midX = (path.fromX + path.toX) / 2
            val midY = (path.fromY + path.toY) / 2
            val dist = hypot(path.toX - path.fromX, path.toY - path.fromY)
            assertTrue(hypot(path.ctrlX - midX, path.ctrlY - midY) >= dist * 0.3f)
        }
    }
}
