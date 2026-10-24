package dev.vishnuv.realitycheck.doomscroll.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2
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
        val path = HomingPath(0f, 1000f, 100f, 800f, 300f, 400f, 300f, 200f)
        assertEquals(0f to 1000f, path.point(0f))
        assertEquals(300f to 200f, path.point(1f))
    }

    @Test
    fun `arrow at impact faces along the straight final approach`() {
        val path = HomingPath(0f, 1000f, 100f, 800f, 300f, 400f, 300f, 200f)
        // last control point is straight below the target, so the arrow arrives pointing up
        assertEquals(0f, path.rotation(1f), 0.5f)
    }

    @Test
    fun `random launches start off screen, roughly aimed, and end with a straight approach`() {
        val random = Random(7)
        repeat(300) {
            val approach = 300f
            val path = HomingPath.random(random, screenW = 1080, screenH = 2400, toX = 200f, toY = 900f, approach = approach)
            assertTrue("starts off screen: $path", path.fromX < 0f || path.fromX > 1080f || path.fromY > 2400f)
            val aim = Math.toDegrees(
                (atan2(path.c1Y - path.fromY, path.c1X - path.fromX) - atan2(path.toY - path.fromY, path.toX - path.fromX)).toDouble()
            ).let { ((it + 540) % 360) - 180 }
            assertTrue("initial aim within 25 degrees, was $aim", kotlin.math.abs(aim) <= 25.01)
            assertEquals(approach, hypot(path.toX - path.c2X, path.toY - path.c2Y), 0.5f)
        }
    }

    @Test
    fun `flight time grows with distance within 450 to 650 ms`() {
        assertEquals(450, flightMillis(0f, 2400))
        assertEquals(650, flightMillis(5000f, 2400))
        assertTrue(flightMillis(1200f, 2400) in 451..649)
    }

    @Test
    fun `a jolt never cuts the death sequence short`() {
        assertEquals(false, shouldPlayReaction(Reaction.JOLT, deathStartedAt = 1_000L, now = 1_000L + DEATH_SEQUENCE_MS - 1))
        assertEquals(true, shouldPlayReaction(Reaction.JOLT, deathStartedAt = 1_000L, now = 1_000L + DEATH_SEQUENCE_MS))
        assertEquals(true, shouldPlayReaction(Reaction.JOLT, deathStartedAt = null, now = 5_000L))
        assertEquals(true, shouldPlayReaction(Reaction.DEATH, deathStartedAt = null, now = 5_000L))
    }
}
