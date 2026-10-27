package dev.vishnuv.realitycheck.scene

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LifeSchedulerTest {
    private fun scheduler(preset: LifePreset, seed: Int = 1) = LifeScheduler(preset, Random(seed))

    @Test fun `a still scene never moves on its own`() {
        assertNull(scheduler(LifePreset.STILL).nextMoment(health = 0f, final = false, hasAlt = true))
    }

    @Test fun `nothing moves once the final stage is reached`() {
        assertNull(scheduler(LifePreset.CREATURE).nextMoment(health = 1f, final = true, hasAlt = true))
    }

    @Test fun `pauses grow as health drops`() {
        val s = scheduler(LifePreset.CREATURE)
        val fresh = (1..50).map { s.nextDelayMs(health = 0f) }
        val hurt = (1..50).map { s.nextDelayMs(health = 0.9f) }
        assertTrue(fresh.max() < hurt.min())
    }

    @Test fun `a badly hurt creature no longer hops or wiggles`() {
        val s = scheduler(LifePreset.CREATURE)
        val moves = (1..200).mapNotNull { s.nextMoment(health = 0.8f, final = false, hasAlt = false)?.move }.toSet()
        assertFalse(Move.HOP in moves)
        assertFalse(Move.WIGGLE in moves)
    }

    @Test fun `objects rock and shudder, they don't hop`() {
        val s = scheduler(LifePreset.OBJECT)
        val moves = (1..200).mapNotNull { s.nextMoment(health = 0f, final = false, hasAlt = false)?.move }.toSet()
        assertTrue(Move.ROCK in moves)
        assertFalse(Move.HOP in moves)
    }

    @Test fun `blinks happen only when the stage has an extra frame`() {
        val s = scheduler(LifePreset.CREATURE)
        val without = (1..200).mapNotNull { s.nextMoment(health = 0f, final = false, hasAlt = false)?.move }.toSet()
        val with = (1..200).mapNotNull { s.nextMoment(health = 0f, final = false, hasAlt = true)?.move }.toSet()
        assertFalse(Move.BLINK in without)
        assertTrue(Move.BLINK in with)
    }

    @Test fun `a moment is short`() {
        val s = scheduler(LifePreset.CREATURE)
        repeat(100) { assertTrue(s.nextMoment(health = 0f, final = false, hasAlt = true)!!.durationMs <= 900) }
    }
}

class MotionCurvesTest {
    private val still = Transform()

    @Test fun `every move starts and ends at rest`() {
        Move.entries.forEach { move ->
            assertEquals("$move start", still, moveTransform(move, t = 0f, energy = 1f).rounded())
            assertEquals("$move end", still, moveTransform(move, t = 1f, energy = 1f).rounded())
        }
    }

    @Test fun `moves actually move halfway through`() {
        Move.entries.filter { it != Move.BLINK }.forEach { move ->
            assertNotEquals("$move", still, moveTransform(move, t = 0.5f, energy = 1f).rounded())
        }
    }

    @Test fun `a blink shows the extra frame mid-way and only then`() {
        assertTrue(moveTransform(Move.BLINK, t = 0.5f, energy = 1f).alt)
        assertFalse(moveTransform(Move.BLINK, t = 0.05f, energy = 1f).alt)
    }

    @Test fun `less energy means smaller moves`() {
        val strong = moveTransform(Move.HOP, t = 0.5f, energy = 1f)
        val weak = moveTransform(Move.HOP, t = 0.5f, energy = 0.3f)
        assertTrue(kotlin.math.abs(weak.dy) < kotlin.math.abs(strong.dy))
    }

    @Test fun `reactions settle back to rest and then report done`() {
        Reaction.entries.forEach { r ->
            assertNull("$r done", reactionTransform(r, elapsedMs = r.durationMs + 1))
            assertEquals("$r start", still, reactionTransform(r, elapsedMs = 0)!!.rounded())
        }
    }

    @Test fun `bracing leans away from the shot and holds`() {
        val braced = braceTransform(progress = 1f)
        assertTrue(braced.rotation < 0f)
        assertTrue(braced.scaleY < 1f)
        assertEquals(still, braceTransform(progress = 0f).rounded())
    }

    @Test fun `transforms combine`() {
        val a = Transform(dx = 0.1f, rotation = 2f, scaleY = 0.9f)
        val b = Transform(dx = 0.05f, rotation = -1f, scaleY = 0.5f, alt = true)
        val c = a + b
        assertEquals(0.15f, c.dx, 1e-4f)
        assertEquals(1f, c.rotation, 1e-4f)
        assertEquals(0.45f, c.scaleY, 1e-4f)
        assertTrue(c.alt)
    }

    private fun Transform.rounded() = Transform(
        dx = r(dx), dy = r(dy), rotation = r(rotation), scaleX = r(scaleX), scaleY = r(scaleY), alt = alt,
    )

    private fun r(v: Float) = (Math.round(v * 1000f) / 1000f).let { if (it == -0f) 0f else it }
}
