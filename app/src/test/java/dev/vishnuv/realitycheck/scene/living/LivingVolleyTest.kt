package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.FAST_FRAME_DELAY_MS
import dev.vishnuv.realitycheck.scene.REACT_FRAME_DELAY_MS
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingVolleyTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)
    private val info = LivingInfo(hasWoken = false, hasHurt = true, hasFinal = true, staysArtHeight = 1f)

    private fun lab(id: String) = livingJson.decodeFromString(Recipe.serializer(), File("src/labScenes/assets/living/$id/recipe.json").readText())

    private fun sim(r: Recipe) = LivingSim(r, squareBody(), info, geo, seed = 3).also { it.start(0, 10, 0); it.step(0) }

    private fun LivingSim.run(from: Long, to: Long, each: (Long) -> Unit = {}) {
        var t = from
        while (t < to) { t = minOf(to, t + 17); step(t); each(t) }
    }

    private fun LivingSim.visibleShots() = shots.count { it.visible }

    private val slide = Recipe(thrown = ThrownSpec(arrives = Arrives.SLIDE_IN), damage = DamageSpec(DamageKind.DENT, where = listOf(Pt(0.5f, 0.5f))))

    @Test fun `a throw starts at a screen edge and lands on the widget`() {
        val s = sim(lab("pigeon"))
        s.hit(1, 10, 0, animate = true)
        val e = s.volleyEdge
        assertNotNull(e)
        val nearEdge = abs(e!!.x) < 60 || abs(e.x - geo.screenW) < 60 || abs(e.y) < 60 || abs(e.y - geo.screenH) < 60
        assertTrue("edge $e", nearEdge)
        s.run(0, THROW_LEAD_MS + 20)
        assertTrue(s.shots[0].visible)
        assertEquals(0, s.markCount)
        var landedAt = -1L
        s.run(THROW_LEAD_MS + 20, 2000) { if (landedAt < 0 && s.markCount == 1) landedAt = it }
        assertTrue("landed at $landedAt", landedAt in THROW_LEAD_MS + 220..THROW_LEAD_MS + 900 + 20)
        assertEquals(1, s.residueCount)
    }

    @Test fun `drops come from the top`() {
        val s = sim(lab("panda"))
        s.hit(1, 10, 0, animate = true)
        assertEquals(1f, s.volleyEdge!!.ny)
    }

    @Test fun `five quick reels queue behind the first throw`() {
        val s = sim(lab("pigeon"))
        listOf(0L, 50L, 100L, 120L, 130L).forEachIndexed { k, t -> s.run(maxOf(0, t - 17), t); s.hit(k + 1, 10, t, animate = true) }
        assertEquals(listOf(380L, 680L, 980L), s.throwerRun!!.releases)
        // The 4th and 5th counted at once: three shots were already on their way
        assertEquals(2, s.markCount)
    }

    @Test fun `ten reels in three seconds never build a backlog`() {
        val s = LivingSim(lab("pigeon"), squareBody(), info, geo, seed = 3).also { it.start(0, 20, 0) }
        var most = 0
        var next = 1
        s.run(0, 6000) {
            if (next <= 10 && it >= (next - 1) * 300L) { s.hit(next, 20, it, animate = true); next++ }
            most = maxOf(most, s.visibleShots())
        }
        assertTrue("at most 3 shots, saw $most", most <= 3)
        assertEquals(10, s.markCount)
        assertFalse(s.volleyActive(6000))
    }

    @Test fun `without a thrower the shot leaves at once`() {
        val s = sim(lab("catbees"))
        s.hit(1, 10, 0, animate = true)
        s.step(1)
        assertTrue(s.shots[0].visible)
        assertNull(s.throwerPose(1))
    }

    @Test fun `with motion off a hit lands at once`() {
        val s = sim(slide)
        s.run(0, 5000)
        s.hit(1, 10, 5000, animate = false)
        assertEquals(1, s.markCount)
        assertEquals(0, s.visibleShots())
        assertEquals(0L, s.frameDelayMs(5000))
    }

    @Test fun `motion off mid-volley still counts the shot in the air`() {
        val s = sim(lab("catbees"))
        s.hit(1, 10, 0, animate = true)
        s.run(0, 50)
        s.hit(2, 10, 50, animate = false)
        assertEquals(1, s.markCount)
        s.run(50, 1000)
        assertEquals(2, s.markCount)
    }

    @Test fun `the thrown thing is held during the wind-up`() {
        val s = sim(lab("pigeon"))
        s.hit(1, 10, 0, animate = true)
        val release = s.throwerRun!!.releases[0]
        s.run(0, release - 100)
        val shot = s.shots[0]
        assertTrue(shot.visible)
        assertEquals(1f, shot.alpha, 0.001f)
        val e = s.volleyEdge!!
        assertTrue(hypot(shot.x - e.x, shot.y - e.y) < throwerSizeDp(80f) * geo.density)
    }

    @Test fun `the frame rate follows what moves`() {
        val s = sim(slide)
        s.run(0, 5000)
        s.hit(1, 10, 5000, animate = true)
        s.run(5000, 5100)
        assertEquals(FAST_FRAME_DELAY_MS, s.frameDelayMs(5100))
        s.run(5100, 5420)
        assertEquals(1, s.markCount)
        assertEquals(REACT_FRAME_DELAY_MS, s.frameDelayMs(5420))
        s.run(5420, 9000)
        assertEquals(240L, s.frameDelayMs(9000))
        s.run(9000, 16_000)
        assertEquals(0L, s.frameDelayMs(16_000))
    }

    @Test fun `the first reel after midnight starts the new day`() {
        val s = LivingSim(lab("pigeon"), squareBody(), info, geo, seed = 3).also { it.start(10, 10, 0) }
        assertEquals(Look.FINAL, s.look)
        s.hit(1, 10, 1000, animate = false)
        assertFalse(s.final)
        assertEquals(1, s.markCount)
    }

    @Test fun `motion off stops always-on motion and the startle`() {
        val s = sim(lab("catbees"))
        s.alwaysOn = true
        s.run(0, 5000)
        assertTrue(s.frameDelayMs(5000) > 0)
        s.hit(1, 10, 5000, animate = false)
        s.run(5000, 6000)
        assertEquals(0L, s.frameDelayMs(6000))
        assertEquals(1f, s.pose.scaleY, 0.0001f)
    }

    @Test fun `a scene without thrower art throws without one`() {
        val noHand = LivingInfo(hasWoken = false, hasHurt = true, hasFinal = true, staysArtHeight = 1f, hasThrower = false)
        val s = LivingSim(lab("pigeon"), squareBody(), noHand, geo, seed = 3).also { it.start(0, 10, 0); it.step(0) }
        s.hit(1, 10, 0, animate = true)
        s.step(1)
        assertNull(s.throwerRun)
        assertTrue(s.shots[0].visible)
    }

    @Test fun `a scene without stays art leaves nothing behind`() {
        val noStays = LivingInfo(hasWoken = false, hasHurt = true, hasFinal = true, staysArtHeight = 1f, hasStays = false)
        val s = LivingSim(lab("pigeon"), squareBody(), noStays, geo, seed = 3).also { it.start(0, 10, 0) }
        s.hit(1, 10, 0, animate = false)
        assertEquals(0, s.residueCount)
    }

    @Test fun `a thrower sliding out comes back for the next throw`() {
        val s = sim(lab("pigeon"))
        s.hit(1, 10, 0, animate = true)
        val run = s.throwerRun!!
        s.run(0, run.leavesAt + 100)
        s.hit(2, 10, run.leavesAt + 100, animate = true)
        assertTrue(run === s.throwerRun)
        s.run(run.leavesAt, run.leavesAt + 150)
        assertTrue(s.throwerPose(s.gameTime)!!.alpha > 0f)
    }

    @Test fun `the target window holds what flies off and what ends low`() {
        val w = targetWindow(geo)
        // Bursts sprayed back toward the thrower reach about 1.8 widths right of the widget
        assertTrue(w.right >= geo.boxX + 1.8f * geo.widgetPx)
        // A finale point at the 1.4 limit, with a flag 0.34 widths tall
        assertTrue(w.bottom >= geo.boxY + (1.4f + 0.17f) * geo.widgetPx)
        assertTrue(w.left >= 0f && w.top >= 0f)
    }
}
