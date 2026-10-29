package dev.vishnuv.realitycheck.scene.living

import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {
    private val body = squareBody()
    private val zones = DamageSpec(DamageKind.BUMP, where = listOf(Pt(0.3f, 0.3f), Pt(0.7f, 0.6f)))

    @Test fun `the same seed and index always give the same mark`() {
        assertEquals(markAt(7, 3, zones, body), markAt(7, 3, zones, body))
    }

    @Test fun `a new mark never moves the earlier ones`() {
        val before = (0 until 10).map { markAt(7, it, zones, body) }
        (10 until 24).forEach { markAt(7, it, zones, body) }
        assertEquals(before, (0 until 10).map { markAt(7, it, zones, body) })
    }

    @Test fun `marks gather around their damage points`() {
        for (i in 0 until 24) {
            val m = markAt(7, i, zones, body)
            assertEquals(i % 2, m.zone)
            val p = zones.where[m.zone]
            assertTrue("mark $i is ${hypot(m.x - p.x, m.y - p.y)} away", hypot(m.x - p.x, m.y - p.y) <= 0.08f)
        }
    }

    @Test fun `marks land on the body`() {
        for (i in 0 until 24) {
            val m = markAt(11, i, zones, body)
            assertTrue(body.solid(m.x, m.y))
        }
    }

    @Test fun `with no damage points marks fall on the body`() {
        for (i in 0 until 24) {
            val m = markAt(11, i, DamageSpec(DamageKind.SPLAT), body)
            assertTrue(m.zone < 0)
            assertTrue(body.solid(m.x, m.y))
        }
    }

    @Test fun `a thin body still gets a point on it`() {
        val stick = gridBody(0.5f, 0.1f, 0.51f, 0.9f)
        val b = stick.bounds
        repeat(50) { seed ->
            val p = stickPoint(Random(seed), stick)
            val centre = Pt((b.left + b.right) / 2, (b.top + b.bottom) / 2)
            assertTrue(stick.solid(p.x, p.y) || p == centre)
        }
    }

    @Test fun `stacked luggage climbs upward`() {
        val stays = StaysSpec(StaysMode.STACK_TOP, size = 0.24f)
        val ys = (0 until 5).map { residueAt(3, it, stays, 0.8f, DamageSpec(), body) }
        ys.zipWithNext().forEach { (a, b) -> assertTrue(b.y < a.y) }
        ys.forEach { assertTrue(it.x in body.bounds.left..body.bounds.right); assertTrue(it.onBody) }
    }

    @Test fun `stuck things follow the damage points`() {
        val stays = StaysSpec(StaysMode.STICK)
        for (i in 0 until 6) {
            val r = residueAt(3, i, stays, 1f, zones, body)
            val m = markAt(3, i, zones, body)
            assertEquals(m.x, r.x)
            assertEquals(m.y, r.y)
        }
    }

    @Test fun `a pile sits on the ground below the body`() {
        val stays = StaysSpec(StaysMode.PILE)
        for (i in 0 until 20) {
            val r = residueAt(3, i, stays, 1f, DamageSpec(), body)
            assertFalse(r.onBody)
            assertTrue(r.y in (body.bounds.bottom - 0.3f)..body.bounds.bottom)
        }
    }

    // Shapes whose middle is empty: a chair (an L), a tyre (a ring), a pair of shoes (two blobs)
    private fun shapes(): List<GridBody> {
        val size = 64
        fun body(solid: (Float, Float) -> Boolean) = GridBody(size, IntArray(size * size) { i ->
            if (solid((i % size + 0.5f) / size, (i / size + 0.5f) / size)) 255 else 0
        })
        return listOf(
            body { x, y -> (x in 0.1f..0.9f && y in 0.1f..0.2f) || (x in 0.1f..0.2f && y in 0.1f..0.9f) },
            body { x, y -> val d = hypot(x - 0.5f, y - 0.5f); d in 0.36f..0.4f },
            body { x, y -> (x in 0.05f..0.2f && y in 0.4f..0.6f) || (x in 0.8f..0.95f && y in 0.4f..0.6f) },
        )
    }

    @Test fun `bodies with an empty middle still get points on them`() {
        for (shape in shapes()) {
            repeat(200) { seed -> val p = stickPoint(Random(seed), shape); assertTrue(shape.solid(p.x, p.y)) }
            for (i in 0 until 24) { val m = markAt(5, i, DamageSpec(DamageKind.SPLAT), shape); assertTrue(shape.solid(m.x, m.y)) }
        }
    }

    @Test fun `fallback points spread out instead of piling on one spot`() {
        val ring = shapes()[1]
        val points = (0 until 24).map { stickPoint(Random(it), ring) }.toSet()
        assertTrue(points.size > 12)
    }

    @Test fun `a mask of the wrong size is refused`() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { GridBody(4, IntArray(3)) }
    }
}
