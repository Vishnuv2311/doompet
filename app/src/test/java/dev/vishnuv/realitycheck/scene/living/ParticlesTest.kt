package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticlesTest {
    @Test fun `a particle moves and falls`() {
        val p = Particles()
        p.spawn(Sprite.DUST, 10f, 50f, vx = 20f, vy = -100f, gravity = 200f, lifeMs = 2000, size0 = 4f, size1 = 4f)
        p.step(1000)
        assertEquals(30f, p.x(0), 1f)
        assertEquals(50f, p.y(0), 1f)
    }

    @Test fun `it fades and dies at the end of its life`() {
        val p = Particles()
        p.spawn(Sprite.Z, 0f, 0f, 0f, 0f, 0f, lifeMs = 1000, size0 = 4f, size1 = 4f)
        assertEquals(1f, p.alpha(0), 0.001f)
        p.step(500)
        assertEquals(0.5f, p.alpha(0), 0.01f)
        p.step(500)
        assertEquals(0, p.count)
    }

    @Test fun `an ambient particle fades in first`() {
        val p = Particles()
        p.spawn(Sprite.SMOKE_LIGHT, 0f, 0f, 0f, 0f, 0f, lifeMs = 1000, size0 = 1f, size1 = 1f, fadeIn = true)
        p.step(100)
        assertEquals(0.5f * 0.9f, p.alpha(0), 0.01f)
    }

    @Test fun `size goes from size0 to size1`() {
        val p = Particles()
        p.spawn(Sprite.SMOKE_GREY, 0f, 0f, 0f, 0f, 0f, lifeMs = 1000, size0 = 2f, size1 = 10f)
        assertEquals(2f, p.size(0), 0.001f)
        p.step(500)
        assertEquals(6f, p.size(0), 0.001f)
    }

    @Test fun `past capacity the oldest is replaced`() {
        val p = Particles(capacity = 3)
        p.spawn(Sprite.STAR, 0f, 0f, 0f, 0f, 0f, 1000, 1f, 1f)
        p.step(10)
        for (s in listOf(Sprite.DUST, Sprite.SPARK, Sprite.FEATHER)) p.spawn(s, 0f, 0f, 0f, 0f, 0f, 1000, 1f, 1f)
        assertEquals(3, p.count)
        assertTrue((0 until p.count).none { p.sprite(it) == Sprite.STAR })
    }

    @Test fun `clear removes one kind`() {
        val p = Particles()
        p.spawn(Sprite.Z, 0f, 0f, 0f, 0f, 0f, 1000, 1f, 1f)
        p.spawn(Sprite.DUST, 0f, 0f, 0f, 0f, 0f, 1000, 1f, 1f)
        p.spawn(Sprite.Z, 0f, 0f, 0f, 0f, 0f, 1000, 1f, 1f)
        p.clear(Sprite.Z)
        assertEquals(1, p.count)
        assertEquals(Sprite.DUST, p.sprite(0))
        p.clear()
        assertEquals(0, p.count)
    }

    @Test fun `alpha0 scales the whole fade and rotation spins`() {
        val p = Particles()
        p.spawn(Sprite.SWEAT, 0f, 0f, 0f, 0f, 0f, lifeMs = 1000, size0 = 1f, size1 = 1f, rot = 10f, spin = 90f, alpha0 = 0.5f)
        p.step(800)
        assertEquals(0.5f * 0.2f, p.alpha(0), 0.01f)
        assertEquals(10f + 72f, p.rot(0), 0.01f)
    }
}
