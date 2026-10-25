package dev.vishnuv.realitycheck.doomscroll.service

import dev.vishnuv.realitycheck.doomscroll.Weapon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `long press shrinks the animal and the next one restores it`() {
        assertEquals(SMALL_ANIMAL_DP, longPressAnimalSize(180, restoreDp = null))
        assertEquals(180, longPressAnimalSize(SMALL_ANIMAL_DP, restoreDp = 180))
        // Already small after a restart: nothing to restore, so grow to the default
        assertEquals(DEFAULT_ANIMAL_DP, longPressAnimalSize(SMALL_ANIMAL_DP, restoreDp = null))
        assertTrue(SMALL_ANIMAL_DP >= MIN_ANIMAL_DP)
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

    @Test
    fun `weapons launched on screen keep the whole weapon visible`() {
        val random = Random(3)
        repeat(300) {
            val inset = 150f
            val bottom = 380f
            val path = HomingPath.random(random, 1080, 2400, toX = 200f, toY = 900f, approach = 300f, edgeInset = inset, bottomInset = bottom)
            assertTrue("inside: $path", path.fromX in inset - 0.01f..1080 - inset + 0.01f && path.fromY <= 2400 - bottom + 0.01f)
        }
    }

    @Test
    fun `heavier weapons fire more shots and hit harder`() {
        val styles = Weapon.entries.map(::weaponStyle)
        assertEquals(listOf(1, 3, 5), styles.map { it.shots })
        assertTrue(styles.zipWithNext().all { (a, b) -> b.recoil > a.recoil && b.squash > a.squash })
        // A burst stays compact: every shot is out within a quarter second
        assertTrue(styles.all { (it.shots - 1) * it.shotSpacingMs <= 250 })
    }

    @Test
    fun `knock back keeps the pet inside its window`() {
        assertEquals(-0.07f * 300 to 0.03f * 300, clampPush(-500f, 500f, 300f))
        assertEquals(5f to -4f, clampPush(5f, -4f, 300f))
    }

    @Test
    fun `the fatal shot plays death once`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        assertEquals(Reaction.DEATH, guard.admit(Reaction.DEATH, shot = 5, now = 1_000))
        assertNull(guard.admit(Reaction.DEATH, shot = 5, now = 1_100))
    }

    @Test
    fun `shots fired before the fatal one still land as hits`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        assertEquals(Reaction.HIT, guard.admit(Reaction.HIT, shot = 4, now = 900))
    }

    @Test
    fun `a later shot landing before the fatal one shows nothing living`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        assertNull(guard.admit(Reaction.HIT, shot = 6, now = 900))
        assertNull(guard.admit(Reaction.JOLT, shot = 7, now = 950))
    }

    @Test
    fun `nothing interrupts or restarts the death sequence`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        guard.admit(Reaction.DEATH, shot = 5, now = 1_000)
        listOf(Reaction.HIT, Reaction.JOLT, Reaction.DEATH).forEachIndexed { i, r ->
            assertNull(guard.admit(r, shot = 6L + i, now = 1_000 + DEATH_SEQUENCE_MS - 1))
        }
        // After it has finished, further shots only jolt the still body
        assertEquals(Reaction.JOLT, guard.admit(Reaction.HIT, shot = 9, now = 1_000 + DEATH_SEQUENCE_MS))
    }

    @Test
    fun `a lost fatal shot counts as death already played`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        guard.fatalShotLost()
        assertEquals(Reaction.JOLT, guard.admit(Reaction.HIT, shot = 6, now = 2_000))
        assertNull(guard.admit(Reaction.DEATH, shot = 7, now = 2_000))
    }

    @Test
    fun `a new day revives`() {
        val guard = DeathGuard()
        guard.fatalShotFired(shot = 5)
        guard.admit(Reaction.DEATH, shot = 5, now = 1_000)
        guard.revived()
        assertEquals(Reaction.HIT, guard.admit(Reaction.HIT, shot = 6, now = 1_100))
    }
}
