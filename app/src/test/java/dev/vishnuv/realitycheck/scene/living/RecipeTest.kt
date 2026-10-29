package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeTest {
    @Test fun `a recipe with only defaults is valid`() {
        val r = Recipe().clamped()
        assertEquals(Being.OBJECT, r.being)
        assertNull(r.thrower)
        assertEquals(DamageKind.NONE, r.damage.kind)
        assertEquals(Ending.COLLAPSE, r.finale.transition)
    }

    @Test fun `numbers are clamped to the lab's ranges`() {
        val r = Recipe(
            thrown = ThrownSpec(size = 5f),
            damage = DamageSpec(size = 0f, where = List(9) { Pt(0.5f, 0.5f) }),
            stays = StaysSpec(size = 3f, cap = 900),
            idle = IdleSpec(speed = 9f),
            hurt = HurtSpec(from = 0f),
            perReel = PerReelSpec(amount = 7f),
            thrower = ThrowerSpec(ThrowAction.THROW, size = 2f),
        ).clamped()
        assertEquals(0.35f, r.thrown.size)
        assertEquals(0.1f, r.damage.size)
        assertEquals(4, r.damage.where.size)
        assertEquals(0.4f, r.stays.size)
        assertEquals(24, r.stays.cap)
        assertEquals(2f, r.idle.speed)
        assertEquals(0.3f, r.hurt.from)
        assertEquals(1f, r.perReel.amount)
        assertEquals(0.7f, r.thrower!!.size)
    }

    @Test fun `points are kept within -0_3 to 1_4`() {
        val r = Recipe(finale = FinaleSpec(at = Pt(-9f, 9f))).clamped()
        assertEquals(Pt(-0.3f, 1.4f), r.finale.at)
    }
}
