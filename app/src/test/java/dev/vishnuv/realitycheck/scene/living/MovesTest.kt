package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Transform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovesTest {
    @Test fun `no amplitude means no movement`() {
        IdleMove.entries.forEach { assertEquals(it.name, Transform(), idleMove(it, 0.37f, 0f, 1)) }
        HurtMove.entries.forEach { assertEquals(it.name, Transform(), hurtMove(it, 0.37f, 0f, 1)) }
        DeadMove.entries.forEach { assertEquals(it.name, Transform(), deadMove(it, 0.37f, 0f)) }
    }

    @Test fun `breathing peaks a quarter cycle in`() {
        assertEquals(1.045f, idleMove(IdleMove.BREATHE, 0.65f, 1f, 0).scaleY, 1e-3f)
    }

    @Test fun `shivering alternates every frame`() {
        val a = hurtMove(HurtMove.SHIVER, 0f, 1f, 0)
        val b = hurtMove(HurtMove.SHIVER, 0f, 1f, 1)
        assertTrue(a.dx != 0f)
        assertEquals(a.dx, -b.dx)
    }

    @Test fun `a hit stops the alive move, then it eases back`() {
        assertEquals(0f, shock(0, 0f), 1e-4f)
        assertEquals(1f, shock(2000, 0f), 1e-4f)
        assertEquals(0.55f, shock(2000, 1f), 1e-4f)
    }

    @Test fun `woken, it jumps then looks around`() {
        assertTrue(startle(200).dy < 0)
        assertEquals(Transform(), startle(500))
        assertTrue(lookAround(500).dx != 0f)
        assertEquals(lookAround(500).dx, -lookAround(900).dx)
        assertEquals(Transform(), lookAround(1900))
    }

    @Test fun `the idle window fades out over its last 600 ms`() {
        assertEquals(0.5f, idleAmplitude(10_000, 10_300, alwaysOn = false), 1e-4f)
        assertEquals(0f, idleAmplitude(11_000, 10_300, alwaysOn = false), 1e-4f)
        assertEquals(1f, idleAmplitude(11_000, 10_300, alwaysOn = true), 1e-4f)
    }

    @Test fun `a sputter coughs once every 1_7 s`() {
        assertTrue(hurtMove(HurtMove.SPUTTER, 0.13f, 1f, 0).dy < 0)
        assertEquals(Transform(), hurtMove(HurtMove.SPUTTER, 0.5f, 1f, 0))
    }
}
