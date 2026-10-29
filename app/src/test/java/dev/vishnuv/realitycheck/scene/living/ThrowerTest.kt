package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThrowerTest {
    // The right edge of a 400 px screen; the widget sits at the left
    private val right = Edge(400f, 450f, -1f, 0f)
    private val throwSpec = ThrowerSpec(ThrowAction.THROW)
    private fun pose(run: ThrowerRun, spec: ThrowerSpec, now: Long) = throwerPose(run, spec, now, sizePx = 60f, widgetPx = 160f, aimX = 60f, aimY = 450f)

    @Test fun `the first throw leaves after the wind-up`() {
        assertEquals(380L, ThrowerRun(right, 0).queue(0))
    }

    @Test fun `quick reels queue 300 ms apart`() {
        val run = ThrowerRun(right, 0)
        assertEquals(listOf(380L, 680L, 980L, 1280L, 1580L), listOf(0L, 50L, 100L, 120L, 130L).map(run::queue))
        assertEquals(listOf(380L, 680L, 980L, 1280L, 1580L), run.releases)
    }

    @Test fun `the thrower stays until after the last throw`() {
        val run = ThrowerRun(right, 0)
        listOf(0L, 50L, 100L, 120L, 130L).forEach { run.queue(it) }
        assertEquals(2230L, run.leavesAt)
        assertTrue(run.showing(2230 + 259))
        assertFalse(run.showing(2230 + 261))
    }

    @Test fun `a throw winds back, then swings through`() {
        val run = ThrowerRun(right, 0)
        val release = run.queue(0)
        assertEquals(35f, pose(run, throwSpec, release - 1).rotation, 0.5f)
        assertEquals(-28f, pose(run, throwSpec, release + 110).rotation, 0.5f)
        assertEquals(0f, pose(run, throwSpec, release + 410).rotation, 0.5f)
    }

    @Test fun `a gun kicks back when it fires`() {
        val run = ThrowerRun(right, 0)
        val release = run.queue(0)
        val gun = ThrowerSpec(ThrowAction.SHOOT, Facing.LEFT)
        assertTrue(pose(run, gun, release + 100).x > pose(run, gun, release - 1).x)
    }

    @Test fun `art that points the wrong way is flipped to aim`() {
        val run = ThrowerRun(right, 0)
        run.queue(0)
        assertTrue(pose(run, ThrowerSpec(ThrowAction.SHOOT, Facing.RIGHT), 300).flip)
        assertFalse(pose(run, ThrowerSpec(ThrowAction.SHOOT, Facing.LEFT), 300).flip)
    }

    @Test fun `it slides in and out from the edge`() {
        val run = ThrowerRun(right, 0)
        run.queue(0)
        assertEquals(0f, pose(run, throwSpec, 0).alpha, 1e-4f)
        assertEquals(1f, pose(run, throwSpec, 200).alpha, 1e-4f)
        assertEquals(0f, pose(run, throwSpec, run.leavesAt + 260).alpha, 1e-4f)
    }

    @Test fun `the thrown thing is held during the wind-up`() {
        assertTrue(heldUntilRelease(380, 200))
        assertFalse(heldUntilRelease(380, 0))
        assertFalse(heldUntilRelease(380, 400))
    }

    @Test fun `it takes throws until it starts to leave`() {
        val run = ThrowerRun(right, 0)
        run.queue(0)
        assertTrue(run.takesThrows(1029))
        assertFalse(run.takesThrows(1030))
    }
}
