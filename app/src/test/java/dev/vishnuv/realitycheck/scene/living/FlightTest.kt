package dev.vishnuv.realitycheck.scene.living

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightTest {
    private val w = 400f
    private val h = 900f
    private val widget = 80f

    @Test fun `drops always come from the top`() {
        repeat(50) { seed ->
            val e = chooseEdge(Arrives.DROP, 60f, 450f, w, h, widget, 10f, Random(seed))
            assertEquals(1f, e.ny)
            assertEquals(-10f, e.y)
        }
    }

    @Test fun `edges too close to the widget are skipped`() {
        repeat(50) { seed ->
            val e = chooseEdge(Arrives.THROW_ARC, 40f, 450f, w, h, widget, 10f, Random(seed))
            assertTrue("came from the left edge", e.nx != 1f)
        }
    }

    @Test fun `a widget near every edge still gets the farthest edge`() {
        val e = chooseEdge(Arrives.SHOOT, 60f, 60f, 120f, 120f, widget, 10f, Random(1))
        assertTrue(e.nx != 0f || e.ny != 0f)
    }

    @Test fun `flight time follows distance at a steady speed`() {
        assertEquals(220L, flightMs(Arrives.SHOOT, 0.5f * w, w, crosses = true))
        assertEquals(500L, flightMs(Arrives.THROW_ARC, 0.65f * w, w, crosses = true))
        assertEquals(900L, flightMs(Arrives.FLY_IN, 3f * w, w, crosses = true))
    }

    @Test fun `near-widget moves keep their short fixed times`() {
        assertEquals(300L, flightMs(Arrives.SLIDE_IN, 999f, w, crosses = false))
        assertEquals(150L, flightMs(Arrives.PUNCH_IN, 999f, w, crosses = false))
        assertEquals(110L, flightMs(Arrives.ZAP, 999f, w, crosses = false))
    }

    @Test fun `only arcs, shots, drops and fliers cross the screen`() {
        assertEquals(setOf(Arrives.THROW_ARC, Arrives.SHOOT, Arrives.DROP, Arrives.FLY_IN), Arrives.entries.filter(::crossesScreen).toSet())
    }

    @Test fun `a flight starts at the edge and ends on the target`() {
        for (a in Arrives.entries) {
            val start = flightPos(a, 400f, 300f, 60f, 500f, 120f, widget, 0f)
            val end = flightPos(a, 400f, 300f, 60f, 500f, 120f, widget, 1f)
            assertEquals(a.name, 400f, start.first, 0.01f); assertEquals(a.name, 300f, start.second, 0.01f)
            assertEquals(a.name, 60f, end.first, 0.01f); assertEquals(a.name, 500f, end.second, 0.01f)
        }
    }

    @Test fun `in flight a thrown thing is about 16 dp at 80 dp`() {
        assertEquals(16f, flightSizeDp(80f), 1e-4f)
        assertEquals(26.4f, flightSizeDp(132f), 1e-4f)
    }

    @Test fun `past the end a flight stays on the target`() {
        for (a in Arrives.entries) assertEquals(a.name, flightPos(a, 400f, 300f, 60f, 500f, 120f, widget, 1f), flightPos(a, 400f, 300f, 60f, 500f, 120f, widget, 4f))
    }

    @Test fun `before layout a zero-width screen does not crash`() {
        assertEquals(220L, flightMs(Arrives.SHOOT, 0f, 0f, crosses = true))
    }

    @Test fun `drops come from the top even when it is close`() {
        repeat(50) { seed -> assertEquals(1f, chooseEdge(Arrives.DROP, 200f, 30f, w, h, widget, 10f, Random(seed)).ny) }
    }

    @Test fun `the farthest edge is the one picked`() {
        assertEquals(-1f, chooseEdge(Arrives.THROW_ARC, 60f, 75f, 300f, 150f, 100f, 10f, Random(1)).nx)
    }
}
