package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingSimTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)
    private val all = LivingInfo(hasWoken = true, hasHurt = true, hasFinal = true, staysArtHeight = 1f)
    private val bump = Recipe(being = Being.CREATURE, face = true, damage = DamageSpec(DamageKind.BUMP, where = listOf(Pt(0.5f, 0.5f))))
    private val sleeper = bump.copy(sleep = SleepSpec(Start.ASLEEP), idle = IdleSpec(IdleMove.BREATHE))

    private fun sim(r: Recipe = bump, info: LivingInfo = all) = LivingSim(r, squareBody(), info, geo, seed = 7)

    // Steps every 50 ms from `from` to `to`; returns the last step's answer
    private fun LivingSim.run(from: Long, to: Long): Boolean {
        var t = from
        var moving = step(t)
        while (t < to) { t = minOf(to, t + 50); moving = step(t) }
        return moving
    }

    private fun LivingSim.has(sprite: Sprite) = (0 until particles.count).any { particles.sprite(it) == sprite }

    @Test fun `a hit adds a mark where the recipe says and grows it in`() {
        val s = sim()
        s.start(0, 10, 0)
        s.step(0)
        s.hitNow(1, 10, 1000)
        assertEquals(1, s.markCount)
        assertEquals(0.5f, s.mark(0).x, 0.05f)
        assertEquals(0.5f, s.mark(0).y, 0.05f)
        assertTrue(s.markScale(0, 1000) < 1f)
        assertEquals(1f, s.markScale(0, 1500), 0.001f)
    }

    @Test fun `marks follow markCount at big limits`() {
        val s = sim()
        s.start(29, 30, 0)
        assertEquals(23, s.markCount)
        assertEquals(1f, s.markScale(22, 0), 0.001f)
    }

    @Test fun `the hurt look shows from hurt_from`() {
        val s = sim()
        s.start(4, 10, 0)
        assertEquals(Look.VICTIM, s.look)
        s.hitNow(5, 10, 100)
        assertEquals(Look.HURT, s.look)

        val plain = sim(info = LivingInfo(hasWoken = false, hasHurt = false, hasFinal = true, staysArtHeight = 1f))
        plain.start(4, 10, 0)
        plain.hitNow(5, 10, 100)
        assertEquals(Look.VICTIM, plain.look)
    }

    @Test fun `a sleeping victim wakes on a hit and shows its woken look`() {
        val s = sim(sleeper)
        s.start(0, 10, 0)
        assertEquals(Look.VICTIM, s.look)
        s.run(0, 1200)
        assertTrue(s.has(Sprite.Z))
        s.hitNow(1, 10, 1200)
        assertEquals(Look.WOKEN, s.look)
        assertTrue(s.has(Sprite.BANG))
        assertFalse(s.has(Sprite.Z))
    }

    @Test fun `at the limit the final image takes over 40 percent in`() {
        val s = sim()
        s.start(9, 10, 0)
        s.run(0, 1000)
        s.hitNow(10, 10, 1000)
        val swap = 1000 + FINALE_DELAY_MS + (FINALE_SWAP_AT * finaleMs(Ending.COLLAPSE)).toLong()
        s.run(1000, swap - 10)
        assertEquals(Look.HURT, s.look)
        assertFalse(s.marksHidden)
        s.run(swap - 10, swap + 10)
        assertEquals(Look.FINAL, s.look)
        assertTrue(s.marksHidden)
        assertTrue(s.final)
    }

    @Test fun `dead at start shows the final at once`() {
        val s = sim()
        s.start(10, 10, 0)
        assertEquals(Look.FINAL, s.look)
        assertEquals(1f, s.finaleProgress, 0.001f)
        assertFalse(s.run(0, 10_000))
    }

    @Test fun `restarted past hurt_from it starts awake and hurt`() {
        val s = sim(sleeper)
        s.start(6, 10, 0)
        assertEquals(Look.HURT, s.look)
        s.run(0, 2000)
        assertFalse(s.has(Sprite.Z))
    }

    @Test fun `the day's body change follows the count`() {
        val s = sim(bump.copy(perReel = PerReelSpec(BodyChange.SINK, amount = 0.5f)))
        s.start(5, 10, 0)
        s.run(0, 1000)
        assertEquals(1 - 0.45f * 0.5f * 0.5f, s.pose.scaleY, 0.01f)
    }

    @Test fun `stuck things appear where they land`() {
        val s = sim(bump.copy(thrown = ThrownSpec(arrives = Arrives.SHOOT, staysIsThrown = true), stays = StaysSpec(StaysMode.STICK)))
        s.start(0, 10, 0)
        for (c in 1..3) s.hitNow(c, 10, c * 400L)
        assertEquals(3, s.residueCount)
        assertEquals(s.markCount, s.residueCount)
        for (i in 0 until 3) {
            assertEquals(s.mark(i).x, s.residue(i).x, 0.001f)
            assertEquals(s.mark(i).y, s.residue(i).y, 0.001f)
        }
    }

    @Test fun `nothing moves after the idle window`() {
        val s = sim()
        s.start(0, 10, 0)
        s.step(0)
        s.hitNow(1, 10, 0)
        assertFalse(s.run(0, 12_000))

        val on = sim()
        on.alwaysOn = true
        on.start(0, 10, 0)
        on.hitNow(1, 10, 0)
        assertTrue(on.run(0, 12_000))
    }

    @Test fun `release mid-volley stops everything`() {
        val s = sim(bump.copy(thrower = ThrowerSpec(ThrowAction.THROW)))
        s.start(0, 10, 0)
        s.hit(1, 10, 0, animate = true)
        s.run(0, 500)
        assertTrue(s.volleyActive(500))
        s.stop()
        assertFalse(s.step(520))
        assertTrue(s.shots.none { it.visible })
        assertFalse(s.volleyActive(520))
        assertEquals(0, s.particles.count)
    }

    @Test fun `the body square only needs redrawing while it changes`() {
        val s = sim()
        s.start(0, 10, 0)
        s.run(0, 500)
        assertTrue(s.bodySettled(500))
        s.hitNow(1, 10, 500)
        s.step(510)
        assertFalse(s.bodySettled(510))
        s.run(510, 1500)
        assertTrue(s.bodySettled(1500))
    }

    @Test fun `stacked things sit on their visible box`() {
        val offset = LivingInfo(hasWoken = true, hasHurt = true, hasFinal = true, staysArtHeight = 0.5f, staysArtOffsetY = 0.1f)
        val s = LivingSim(bump.copy(stays = StaysSpec(StaysMode.STACK_TOP, size = 0.2f)), squareBody(), offset, geo, seed = 7)
        s.start(2, 10, 0)
        assertEquals(s.residue(0).y - 0.1f * 0.2f, s.residueY(0, 0), 0.0001f)
    }

    @Test fun `a sleeper hit with motion off sleeps on`() {
        val s = sim(sleeper)
        s.start(0, 10, 0)
        s.hit(1, 10, 100, animate = false)
        assertEquals(Look.VICTIM, s.look)
        assertEquals(1, s.markCount)
    }

    @Test fun `past hurt_from a sleeper hit with motion off is awake`() {
        val s = sim(sleeper)
        s.start(4, 10, 0)
        s.hit(5, 10, 100, animate = false)
        assertEquals(Look.HURT, s.look)
    }
}
