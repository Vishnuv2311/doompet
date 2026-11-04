package dev.vishnuv.realitycheck.scene.frames

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)

    @Test fun `the target window is today's`() {
        val w = targetWindow(geo)
        assertEquals(-60f, w.left); assertEquals(348f, w.top); assertEquals(340f, w.right); assertEquals(716f, w.bottom)
    }

    @Test fun `a stage box can start off screen`() {
        val r = stageRect(geo, StageBox(2f, 0.5f, 0.5f))
        assertEquals(-60f, r.left); assertEquals(380f, r.top); assertEquals(260f, r.right); assertEquals(700f, r.bottom)
        // The window it is drawn in runs off screen with it, where drawing is clipped
        assertEquals(-60f, targetWindow(geo).left)
    }

    @Test fun `a stage's reach right of the widget's left edge is at least the widget`() {
        assertEquals(1f, stageReach(StageBox()))
        assertEquals(1.9f, stageReach(StageBox(2f, 0.1f, 0.5f)), 0.001f)
        assertEquals(1f, stageReach(StageBox(1.2f, 0.5f, 0f)))
    }

    @Test fun `edges come only from the allowed sides`() {
        repeat(50) { seed ->
            val e = chooseEdge(listOf(Side.TOP), 100f, 540f, 400f, 900f, 160f, 10f, Random(seed))
            assertEquals(-10f, e.y); assertEquals(1f, e.ny)
        }
    }

    @Test fun `a side too close to the widget is skipped unless it is the only one`() {
        // The left edge is 100 px away (< 0.9 * 160); with LEFT and RIGHT allowed it is never picked
        repeat(50) { assertEquals(-1f, chooseEdge(listOf(Side.LEFT, Side.RIGHT), 100f, 540f, 400f, 900f, 160f, 0f, Random(it)).nx) }
        assertEquals(1f, chooseEdge(listOf(Side.LEFT), 100f, 540f, 400f, 900f, 160f, 0f, Random(1)).nx)
    }

    @Test fun `the same seed picks the same edge`() {
        assertEquals(
            chooseEdge(Side.entries, 100f, 540f, 400f, 900f, 160f, 0f, Random(7)),
            chooseEdge(Side.entries, 100f, 540f, 400f, 900f, 160f, 0f, Random(7)),
        )
    }

    @Test fun `a path starts and ends where it should and arcs up`() {
        val o = XY()
        pathPos(0f, 500f, 200f, 500f, 0.3f, 0f, o); assertEquals(0f, o.x, 0.01f); assertEquals(500f, o.y, 0.01f)
        pathPos(0f, 500f, 200f, 500f, 0.3f, 1f, o); assertEquals(200f, o.x, 0.01f)
        pathPos(0f, 500f, 200f, 500f, 0.3f, 0.5f, o); assertEquals(470f, o.y, 0.01f) // half of the 60 px lift
        pathPos(0f, 500f, 200f, 500f, 0f, 0.5f, o); assertEquals(500f, o.y, 0.01f)
        assertEquals(0f, pathAngle(0f, 500f, 200f, 500f, 0f, 0.5f), 0.01f)
        assertTrue(pathAngle(0f, 500f, 200f, 500f, 0.3f, 0.1f) < 0f)
    }
}
