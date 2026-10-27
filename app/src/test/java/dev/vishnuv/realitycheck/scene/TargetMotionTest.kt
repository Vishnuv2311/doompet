package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetMotionTest {
    private val motion = TargetMotion()

    @Test fun `at rest nothing moves`() {
        assertFalse(motion.moving(now = 0))
        assertEquals(Transform(), motion.transform(now = 0))
    }

    @Test fun `a reaction moves until it has played out`() {
        motion.react(Reaction.IMPACT, now = 1000)
        assertTrue(motion.moving(now = 1100))
        assertFalse(motion.moving(now = 1000 + Reaction.IMPACT.durationMs + 1))
    }

    @Test fun `a life moment moves until it ends`() {
        motion.play(Moment(Move.HOP), energy = 1f, now = 0)
        assertTrue(motion.moving(now = 200))
        assertTrue(motion.transform(now = Move.HOP.durationMs / 2).dy < 0f)
        assertFalse(motion.moving(now = Move.HOP.durationMs + 1))
    }

    @Test fun `bracing eases in, holds, and eases back out`() {
        motion.brace(true, now = 0)
        assertTrue(motion.moving(now = 50))
        val held = motion.transform(now = 1000)
        assertTrue(held.rotation < 0f)
        assertFalse(motion.moving(now = 1000))
        motion.brace(false, now = 1000)
        assertTrue(motion.moving(now = 1050))
        assertEquals(Transform(), motion.transform(now = 2000))
    }

    @Test fun `a hit cuts a life moment short`() {
        motion.play(Moment(Move.WIGGLE), energy = 1f, now = 0)
        motion.react(Reaction.IMPACT, now = 100)
        assertFalse(motion.moving(now = 100 + Reaction.IMPACT.durationMs + 1))
    }

    @Test fun `the extra frame shows only during a blink`() {
        motion.play(Moment(Move.BLINK), energy = 1f, now = 0)
        assertTrue(motion.transform(now = Move.BLINK.durationMs / 2).alt)
        assertFalse(motion.transform(now = Move.BLINK.durationMs + 1).alt)
    }
}
