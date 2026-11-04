package dev.vishnuv.realitycheck.scene.frames

import dev.vishnuv.realitycheck.scene.FAST_FRAME_DELAY_MS
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePlayerTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)

    private fun player(scene: SceneFile = testScene(), seed: Int = 3) = FramePlayer(scene, geo, seed)

    private fun FramePlayer.run(from: Long, to: Long, each: (Long) -> Unit = {}) {
        var t = from
        while (t < to) { t = minOf(to, t + 17); step(t); each(t) }
    }

    @Test fun `on show the stage idle plays for 4 s, then holds`() {
        val p = player(); p.start(0, 10, 0); p.step(0)
        assertEquals(0, p.victimFrame)
        p.run(0, 600); assertEquals(1, p.victimFrame)
        p.run(600, 3000); assertTrue(p.frameDelayMs(3000) > 0)
        p.run(3000, 4100); assertEquals(0L, p.frameDelayMs(4100))
    }

    @Test fun `a reel throws from an allowed edge and the victim reacts when it lands`() {
        val p = player(); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true); p.step(1)
        assertTrue(p.thrower.visible)
        val e = p.volleyEdge!!; assertTrue(e.nx != 0f) // LEFT or RIGHT only
        p.run(1, 190); assertFalse(p.shots[0].visible) // release at 200 ms (position 2 at 10 fps)
        p.run(190, 260); assertTrue(p.shots[0].visible)
        p.run(260, 790); assertTrue(p.victimFrame in 0..1) // still idle0
        p.step(810); assertEquals(2, p.victimFrame) // lands at 800 (200 + 600): hit0 starts
        p.run(810, 1120); assertTrue(p.victimFrame in 0..1) // hit0 is 300 ms, then idle0
    }

    @Test fun `a hit that reaches a new stage plays its enter clip`() {
        val p = player(); p.start(9, 10, 0); p.hit(10, 10, 0, animate = true)
        p.run(0, 900); assertEquals(6, p.victimFrame)
        p.run(900, 1100); assertEquals(7, p.victimFrame)
        p.run(1100, 1300); assertEquals(8, p.victimFrame)
        assertEquals(2, p.stage)
    }

    @Test fun `the stage moves when the shot lands, not at the reel`() {
        val p = player(); p.start(0, 10, 0); p.hit(5, 10, 0, animate = true)
        p.run(0, 100); assertEquals(0, p.stage)
        p.run(100, 810); assertEquals(1, p.stage); assertEquals(5, p.victimFrame)
    }

    @Test fun `ten reels in three seconds keep at most three shots and end on the latest stage`() {
        val p = player(); p.start(0, 20, 0)
        var most = 0
        var next = 1
        p.run(0, 6000) {
            if (next <= 10 && it >= (next - 1) * 300L) { p.hit(next, 20, it, animate = true); next++ }
            most = maxOf(most, p.shots.count { s -> s.visible })
        }
        assertTrue("at most 3 shots, saw $most", most in 1..3)
        assertEquals(stageFor(testScene(), 10, 20), p.stage)
        assertEquals(1, p.stage)
        assertFalse(p.volleyActive(6000))
    }

    @Test fun `motion off moves the stage at once and stops`() {
        val p = player(); p.start(0, 10, 0); p.run(0, 5000)
        p.hit(5, 10, 5000, animate = false)
        assertEquals(1, p.stage); assertEquals(4, p.victimFrame)
        assertEquals(0L, p.frameDelayMs(5000))
    }

    @Test fun `motion off stops keep-moving until the next animated hit`() {
        val p = player(); p.alwaysOn = true; p.start(0, 10, 0)
        p.run(0, 5000); assertTrue(p.frameDelayMs(5000) > 0)
        p.hit(1, 10, 5000, animate = false)
        p.run(5000, 6000); assertEquals(0L, p.frameDelayMs(6000))
        p.hit(2, 10, 6000, animate = true); p.step(6000)
        assertTrue(p.frameDelayMs(6000) > 0)
    }

    @Test fun `idle stops 10 s after a landing`() {
        val p = player(); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true)
        p.run(0, 10_700); assertTrue(p.frameDelayMs(10_700) > 0)
        p.run(10_700, 10_900); assertEquals(0L, p.frameDelayMs(10_900))
    }

    @Test fun `the first reel after midnight starts the day over`() {
        val p = player(); p.start(10, 10, 0); assertEquals(2, p.stage)
        p.hit(1, 10, 1000, animate = false)
        assertEquals(0, p.stage)
    }

    @Test fun `a scene without a throw reacts at once`() {
        val p = player(testScene(toss = null)); p.start(0, 10, 0)
        p.hit(1, 10, 0, animate = true); p.step(0)
        assertEquals(2, p.victimFrame)
        assertFalse(p.volleyActive(0))
    }

    @Test fun `a throw without a thrower starts just off screen`() {
        val p = player(testScene(testThrow(thrower = false))); p.start(0, 10, 0)
        p.hit(1, 10, 0, animate = true); p.step(1)
        assertFalse(p.thrower.visible)
        val s = p.shots[0]
        assertTrue(s.visible)
        assertTrue("x ${s.x}", s.x < 0f || s.x > 400f)
    }

    @Test fun `the thrower faces the victim`() {
        fun flip(edges: List<Side>, faces: Faces): Boolean {
            val p = player(testScene(testThrow(edges = edges, faces = faces))); p.start(0, 10, 0)
            p.hit(1, 10, 0, animate = true); p.step(1)
            assertTrue(p.thrower.visible)
            return p.thrower.flip
        }
        assertTrue(flip(listOf(Side.RIGHT), Faces.RIGHT))
        assertFalse(flip(listOf(Side.LEFT), Faces.RIGHT))
        assertFalse(flip(listOf(Side.TOP), Faces.NONE))
    }

    @Test fun `held frames don't redraw`() {
        val s = testScene().let { it.copy(clips = it.clips + ("idle0" to Clip(listOf(0, 0, 0, 0, 1), 10f))) }
        val p = player(s); p.start(0, 10, 0); p.step(0)
        assertEquals(400L, p.frameDelayMs(0))
    }

    @Test fun `a shot in flight draws at 30 fps`() {
        val p = player(); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true)
        p.run(0, 500)
        assertEquals(FAST_FRAME_DELAY_MS, p.frameDelayMs(500))
    }

    @Test fun `the same seed, count and limit pick the same edge`() {
        val a = player(seed = 5).also { it.start(0, 10, 0); it.hit(1, 10, 0, animate = true) }
        val b = player(seed = 5).also { it.start(0, 10, 0); it.hit(1, 10, 0, animate = true) }
        assertNotNull(a.volleyEdge)
        assertEquals(a.volleyEdge, b.volleyEdge)
    }

    @Test fun `the after part carries the shot away, then frees it`() {
        val s = testScene(testThrow().copy(after = After(dx = 0.5f, dy = 0.3f, ms = 400)))
        val p = player(s); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true)
        val hx = 100f
        val hy = 540f
        p.run(0, 810); val near = hypot(p.shots[0].x - hx, p.shots[0].y - hy)
        p.run(810, 1000); assertTrue(p.shots[0].visible)
        assertTrue(hypot(p.shots[0].x - hx, p.shots[0].y - hy) > near)
        p.run(1000, 1300); assertFalse(p.shots[0].visible)
        assertFalse(p.volleyActive(1300))
    }

    // Review fixes

    @Test fun `a reel arriving just after a full volley's shot ends does not crash`() {
        val p = player(); p.start(0, 10, 0)
        for (k in 1..3) p.hit(k, 10, 0, animate = true)
        p.run(0, 799) // shot 1 lands at 800: no frame between 799 and the reel at 801
        p.hit(4, 10, 801, animate = true)
        p.run(801, 3000)
        assertFalse(p.volleyActive(3000))
    }

    @Test fun `the last reels reach the end even when every shot already landed`() {
        val s = testScene(testThrow(thrower = false).copy(after = After(dx = 0.3f, dy = 0.3f, ms = 2000)))
        val p = player(s); p.start(0, 10, 0)
        for (k in 1..3) p.hit(k, 10, 0, animate = true)
        p.run(0, 1300) // all three landed; they are still in their after part
        for (k in 4..10) p.hit(k, 10, 1300, animate = true)
        p.run(1300, 20_000)
        assertEquals(2, p.stage)
        assertEquals(8, p.victimFrame)
    }

    @Test fun `a later landing does not cut the death short`() {
        val base = testScene(testThrow(thrower = false))
        val s = base.copy(
            clips = base.clips + ("death" to Clip(listOf(6, 6, 7, 7), 4f)),
            stages = base.stages.dropLast(1) + Stage(1f, "dead", hit = "hit1", enter = "death"),
        )
        val p = player(s); p.start(8, 10, 0)
        p.hit(9, 10, 0, animate = true); p.hit(10, 10, 0, animate = true)
        val seen = mutableSetOf<Int>()
        p.run(0, 2000) { seen += p.victimFrame }
        assertTrue("frames $seen", 7 in seen)
        assertEquals(8, p.victimFrame)
    }

    @Test fun `a shot landing after motion went off does not start the idle again`() {
        val p = player(); p.start(0, 10, 0)
        p.run(0, 5000)
        p.hit(1, 10, 5000, animate = true)
        p.run(5000, 5100)
        p.hit(2, 10, 5100, animate = false)
        p.run(5100, 6500) // the shot lands at 5800 and its hit clip ends at 6100
        assertEquals(0L, p.frameDelayMs(6500))
    }

    @Test fun `a frame timed just before the reel still shows the thrower`() {
        val p = player(); p.start(0, 10, 0)
        p.hit(1, 10, 1000, animate = true)
        p.step(990) // the next vsync's frame time can be a little earlier than the reel's
        assertTrue(p.thrower.visible)
    }

    @Test fun `the thrower's next throw wakes the clock on time`() {
        val base = testScene()
        val s = base.copy(
            clips = base.clips + ("hand" to Clip(listOf(9, 10, 10, 10, 10, 10, 10, 10), 10f)),
            toss = testThrow().let { it.copy(thrower = it.thrower!!.copy(release = 1), thrown = it.thrown.copy(ms = 100)) },
        )
        val p = player(s); p.start(0, 10, 0)
        p.hit(1, 10, 0, animate = true); p.hit(2, 10, 0, animate = true)
        p.run(0, 500)
        // The second throw's wind-up starts at 800, before its release at 900
        assertEquals(300L, p.frameDelayMs(500))
    }

    // Battery saver: the fewest frames

    @Test fun `fewest frames play the reduced clips at the same times`() {
        val p = player(weightedScene()); p.fewest = true; p.start(0, 10, 0)
        p.hit(1, 10, 0, animate = true)
        p.run(0, 790); assertEquals(0, p.victimFrame) // idle0 at the fewest is frame 0 only
        p.step(810); assertEquals(2, p.victimFrame) // still lands at 800
        p.run(810, 1090); assertEquals(2, p.victimFrame) // hit0 [2, 2, 2] never shows 3
    }

    @Test fun `switching to fewest mid-volley keeps the shot's timing`() {
        val p = player(weightedScene()); p.start(0, 10, 0)
        p.hit(1, 10, 0, animate = true); p.run(0, 400)
        p.fewest = true
        p.run(400, 790); assertTrue(p.shots[0].visible); assertEquals(10, p.shots[0].frame)
        p.step(810); assertEquals(2, p.victimFrame)
    }

    @Test fun `keep-moving at the fewest holds a one-frame idle still`() {
        val p = player(weightedScene()); p.alwaysOn = true; p.fewest = true; p.start(0, 10, 0)
        p.run(0, 5000); assertEquals(0L, p.frameDelayMs(5000))
    }

    @Test fun `a poke moves a resting victim for 4 s`() {
        val p = player(); p.start(0, 10, 0); p.run(0, 4100); assertEquals(0L, p.frameDelayMs(4100))
        assertTrue(p.poke(5000)); assertTrue(p.frameDelayMs(5000) > 0)
        p.run(5000, 8900); assertTrue(p.frameDelayMs(8900) > 0)
        p.run(8900, 9100); assertEquals(0L, p.frameDelayMs(9100))
    }

    @Test fun `a poke is ignored during a volley`() {
        val p = player(); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true); assertFalse(p.poke(100))
    }

    @Test fun `a poke doesn't cut a hit clip or shorten the idle after a hit`() {
        val p = player(); p.start(0, 10, 0); p.hit(1, 10, 0, animate = true); p.run(0, 810)
        assertEquals(2, p.victimFrame); assertTrue(p.poke(820)); p.step(830); assertTrue(p.victimFrame in 2..3)
        p.run(830, 9000); assertTrue(p.frameDelayMs(9000) > 0) // 10 s from the landing, not 4 s from the poke
    }

    @Test fun `landedCount moves when the shot lands, with the latest count`() {
        val p = player(); p.start(3, 10, 0); assertEquals(3, p.landedCount)
        p.hit(4, 10, 0, animate = true); p.hit(5, 10, 100, animate = true); p.run(0, 700); assertEquals(3, p.landedCount)
        p.run(700, 810); assertEquals(5, p.landedCount)
    }

    @Test fun `landedCount moves at once with no motion or no throw`() {
        val a = player(); a.start(3, 10, 0); a.hit(4, 10, 0, animate = false); assertEquals(4, a.landedCount)
        val b = player(testScene(toss = null)); b.start(3, 10, 0); b.hit(4, 10, 0, animate = true); assertEquals(4, b.landedCount)
    }

    @Test fun `after moving right, throws come from the left`() {
        repeat(20) { seed ->
            val p = player(seed = seed); p.start(0, 10, 0)
            p.moveTo(Geometry(400f, 900f, 220f, 460f, 160f, 2f)); p.hit(1, 10, 0, animate = true)
            assertEquals(1f, p.volleyEdge!!.nx, 0f) // the right edge is under 0.9 widgets away
        }
    }

    @Test fun `moving shifts where shots land`() {
        val p = player(); val x = p.hitX; p.moveTo(Geometry(400f, 900f, 220f, 460f, 160f, 2f)); assertEquals(x + 200f, p.hitX, 0.01f)
    }

    @Test fun `landNow lands a shot in the air and ends the volley`() {
        val p = player(); p.start(4, 10, 0); p.hit(5, 10, 0, animate = true); p.run(0, 100); p.landNow(100)
        assertFalse(p.volleyActive(100)); assertFalse(p.thrower.visible); assertEquals(5, p.landedCount); assertEquals(1, p.stage)
    }

    @Test fun `landNow with nothing in the air changes nothing`() {
        val p = player(); p.start(3, 10, 0); p.run(0, 100); val f = p.victimFrame; p.landNow(100); p.step(101)
        assertEquals(f, p.victimFrame); assertEquals(3, p.landedCount)
    }
}
