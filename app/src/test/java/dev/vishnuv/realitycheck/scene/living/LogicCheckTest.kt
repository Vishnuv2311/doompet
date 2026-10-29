package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// A 64 px body solid inside [x0, x1) × [y0, y1)
fun gridBody(x0: Float, y0: Float, x1: Float, y1: Float, size: Int = 64): GridBody {
    val alpha = IntArray(size * size) { i ->
        val x = (i % size + 0.5f) / size
        val y = (i / size + 0.5f) / size
        if (x in x0..x1 && y in y0..y1) 255 else 0
    }
    return GridBody(size, alpha)
}

fun squareBody() = gridBody(0.2f, 0.2f, 0.8f, 0.8f)

fun wideBody() = gridBody(0.05f, 0.4f, 0.95f, 0.7f)

class LogicCheckTest {
    private fun assertFix(recipe: Recipe, fix: Fix, check: (Recipe) -> Unit = {}) {
        val out = checkLogic(recipe, "", squareBody())
        assertTrue("expected $fix in ${out.fixes}", fix in out.fixes)
        check(out.recipe)
    }

    private val cat = Recipe(being = Being.CREATURE, face = true)
    private val thing = Recipe(being = Being.OBJECT, face = false)

    @Test fun `a thing with no face starts awake`() =
        assertFix(thing.copy(sleep = SleepSpec(Start.ASLEEP)), Fix.NO_FACE_CANT_SLEEP) { assertEquals(Start.AWAKE, it.sleep.start) }

    @Test fun `asleep it only breathes`() =
        assertFix(cat.copy(sleep = SleepSpec(Start.ASLEEP), idle = IdleSpec(IdleMove.WAG)), Fix.ASLEEP_STAYS_STILL) {
            assertEquals(IdleMove.BREATHE, it.idle.move)
        }

    @Test fun `a thing has no tears, sweat or breath`() {
        val out = checkLogic(
            thing.copy(idle = IdleSpec(IdleMove.BREATHE, effect = Effect.SWEAT), hurt = HurtSpec(move = HurtMove.PANT, effect = Effect.TEARS), dead = DeadMove.FAINT),
            "", squareBody(),
        )
        assertEquals(Effect.NONE, out.recipe.hurt.effect)
        assertEquals(Effect.NONE, out.recipe.idle.effect)
        assertEquals(IdleMove.NONE, out.recipe.idle.move)
        assertEquals(HurtMove.SAG, out.recipe.hurt.move)
        assertEquals(DeadMove.STILL, out.recipe.dead)
        assertTrue(out.fixes.containsAll(listOf(Fix.NO_FACE_NO_TEARS, Fix.NO_FACE_NO_SWEAT, Fix.NO_FACE_NO_BREATH, Fix.NO_FACE_PANT_TO_SAG, Fix.NO_FACE_FAINT_TO_STILL)))
    }

    @Test fun `local damage never tints the whole body`() {
        assertFix(cat.copy(damage = DamageSpec(DamageKind.BUMP), perReel = PerReelSpec(colour = Colour.BRUISE)), Fix.LOCAL_DAMAGE_NO_TINT) {
            assertEquals(Colour.NONE, it.perReel.colour)
        }
        assertFix(cat.copy(damage = DamageSpec(DamageKind.BUMP), perReel = PerReelSpec(colour = Colour.SOOT)), Fix.LOCAL_DAMAGE_NO_TINT)
        val burnt = checkLogic(thing.copy(damage = DamageSpec(DamageKind.SCORCH), perReel = PerReelSpec(colour = Colour.SOOT)), "", squareBody())
        assertEquals(Colour.SOOT, burnt.recipe.perReel.colour)
    }

    @Test fun `a thing that flies off can't also stay`() =
        assertFix(cat.copy(thrown = ThrownSpec(then = Then.FLY_OFF, staysIsThrown = true), stays = StaysSpec(StaysMode.STICK)), Fix.FLIES_OFF_CANT_STAY) {
            assertEquals(StaysMode.NONE, it.stays.mode)
        }

    @Test fun `a thing that bounces off ends in a pile`() =
        assertFix(cat.copy(thrown = ThrownSpec(then = Then.BOUNCE, staysIsThrown = true), stays = StaysSpec(StaysMode.STICK)), Fix.BOUNCES_TO_PILE) {
            assertEquals(StaysMode.PILE, it.stays.mode)
        }

    @Test fun `swallowing needs a target`() =
        assertFix(cat.copy(thrown = ThrownSpec(then = Then.SWALLOW)), Fix.SWALLOW_NEEDS_TARGET) { assertEquals(Then.AUTO, it.thrown.then) }

    @Test fun `dropped damage moves up to the top of the body`() =
        assertFix(cat.copy(thrown = ThrownSpec(arrives = Arrives.DROP), damage = DamageSpec(DamageKind.BUMP, where = listOf(Pt(0.5f, 0.75f)))), Fix.DROP_LANDS_ON_TOP) {
            assertEquals(0.25f, it.damage.where.single().y, 0.02f)
        }

    @Test fun `a creature is not turned upside down unless asked`() {
        val flip = cat.copy(finale = FinaleSpec(Ending.FLIP))
        val fixed = checkLogic(flip, "My cat. Pellets.", squareBody())
        assertEquals(Ending.TIP_OVER, fixed.recipe.finale.transition)
        assertTrue(Fix.NOT_UPSIDE_DOWN in fixed.fixes)
        val asked = checkLogic(flip, "It ends up on its back, legs kicking", squareBody())
        assertEquals(Ending.FLIP, asked.recipe.finale.transition)
        assertTrue(asked.fixes.isEmpty())
    }

    @Test fun `a wide picture slumps instead of tipping over`() {
        val tipped = checkLogic(cat.copy(finale = FinaleSpec(Ending.TIP_OVER)), "", wideBody())
        assertEquals(Ending.SLUMP, tipped.recipe.finale.transition)
        assertEquals(listOf(Fix.LYING_SLUMPS), tipped.fixes)
        val flipped = checkLogic(cat.copy(finale = FinaleSpec(Ending.FLIP)), "", wideBody())
        assertEquals(Ending.SLUMP, flipped.recipe.finale.transition)
        assertEquals(listOf(Fix.NOT_UPSIDE_DOWN), flipped.fixes)
    }

    @Test fun `a sound recipe has no fixes`() {
        // The pigeon from tools/motion-lab/real/scenes/pigeon.json
        val pigeon = Recipe(
            being = Being.CREATURE, face = true,
            thrower = ThrowerSpec(ThrowAction.THROW, size = 0.4f),
            thrown = ThrownSpec(Arrives.THROW_ARC, spin = true, size = 0.15f, then = Then.BOUNCE),
            impact = ImpactSpec(burst = Burst.FEATHERS),
            damage = DamageSpec(DamageKind.BUMP, where = listOf(Pt(0.45f, 0.45f), Pt(0.6f, 0.55f)), size = 0.16f),
            stays = StaysSpec(StaysMode.SCATTER, size = 0.16f, cap = 20),
            idle = IdleSpec(IdleMove.BOB), hurt = HurtSpec(0.5f, HurtMove.SHIVER), dead = DeadMove.STILL,
            finale = FinaleSpec(Ending.TIP_OVER, After.FLAG, Pt(1.1f, 0.6f)),
        )
        assertEquals(emptyList<Fix>(), checkLogic(pigeon, "A pigeon on a ledge. Kids throw pebbles at it.", squareBody()).fixes)
    }

    @Test fun `with no body shape the shape rules are skipped`() {
        val r = cat.copy(
            thrown = ThrownSpec(arrives = Arrives.DROP),
            damage = DamageSpec(DamageKind.BUMP, where = listOf(Pt(0.5f, 0.75f))),
            finale = FinaleSpec(Ending.TIP_OVER),
        )
        val out = checkLogic(r, "", null)
        assertEquals(r, out.recipe)
        assertTrue(out.fixes.isEmpty())
    }

    @Test fun `a picture's end aspect counts the day's swelling`() {
        assertEquals(1f, endAspect(squareBody(), PerReelSpec()), 0.02f)
        assertTrue(endAspect(squareBody(), PerReelSpec(BodyChange.INFLATE, amount = 0.8f)) >= LYING_ASPECT)
    }

    @Test fun `a thrown thing that becomes the pile drops into it`() =
        assertEquals(Outcome.TO_RESIDUE, outcomeOf(cat.copy(thrown = ThrownSpec(staysIsThrown = true), stays = StaysSpec(StaysMode.PILE))))

    @Test fun `lightning flashes and is gone`() =
        assertEquals(Outcome.FLASH, outcomeOf(cat.copy(thrown = ThrownSpec(arrives = Arrives.ZAP))))

    @Test fun `explicit then wins`() =
        assertEquals(Outcome.SWALLOW, outcomeOf(cat.copy(thrown = ThrownSpec(then = Then.SWALLOW, target = Pt(0.5f, 0.3f)))))
}
