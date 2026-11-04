package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class VictimPlaceTest {
    // minX 20, maxX 780, minY 120, maxY 1510
    private val b = VictimBounds(1000, 2000, 200, 70, 20, 120, 220)

    @Test fun `the default spot is left at 52 percent`() = assertEquals(SpotPx(20, 1040), b.px(VictimSpot()))

    @Test fun `the right side sits the margin from the right edge`() = assertEquals(780, b.px(VictimSpot(VictimSide.RIGHT, 0.5f)).x)

    @Test fun `a scene that spills right sits far enough in to show it`() {
        // Its stage reaches 380 px right of the widget's left edge
        val wide = VictimBounds(1000, 2000, 200, 70, 20, 120, 220, rightReachPx = 380)
        assertEquals(600, wide.px(VictimSpot(VictimSide.RIGHT, 0.5f)).x)
        assertEquals(600, wide.clamp(5000f, 1000f).x)
        assertEquals(VictimSide.RIGHT, wide.drop(600, 1000).side)
    }

    @Test fun `a drag stays inside the bounds`() = assertEquals(SpotPx(20, 1510), b.clamp(-50f, 5000f))

    @Test fun `a drop picks the nearer side by the widget's centre`() {
        assertEquals(VictimSide.LEFT, b.drop(399, 1000).side)
        assertEquals(VictimSide.RIGHT, b.drop(400, 1000).side)
    }

    @Test fun `a drop keeps the height as a fraction`() = assertEquals(0.5f, b.drop(400, 1000).y, 0.001f)

    @Test fun `a saved spot stays on a smaller screen`() {
        val small = VictimBounds(1000, 1000, 200, 70, 20, 120, 220)
        assertEquals(SpotPx(780, 510), small.px(VictimSpot(VictimSide.RIGHT, 0.95f)))
    }

    @Test fun `no room still gives a place`() {
        val tiny = VictimBounds(300, 400, 200, 70, 200, 120, 220)
        assertEquals(120, tiny.px(VictimSpot()).y)
        assertEquals(200, tiny.px(VictimSpot()).x)
        assertEquals(200, tiny.clamp(0f, 0f).x)
    }

    @Test fun `bad saved values fall back`() {
        assertEquals(VictimSpot(VictimSide.RIGHT, 0.7f), VictimSpot.decode("RIGHT", 0.7f))
        assertEquals(VictimSpot(), VictimSpot.decode("sideways", null))
        assertEquals(DEFAULT_VICTIM_Y, VictimSpot.decode(null, Float.NaN).y)
        assertEquals(1f, VictimSpot.decode("LEFT", 3f).y)
    }

    @Test fun `the snap runs from start to end and stays there`() {
        assertEquals(100, snapX(100, 20, 0))
        assertEquals(20, snapX(100, 20, SNAP_MS))
        assertEquals(20, snapX(100, 20, SNAP_MS * 2))
    }

    @Test fun `throws start off the far side`() {
        assertEquals(1050f, throwFromX(100f, 1000f, 50f))
        assertEquals(-50f, throwFromX(900f, 1000f, 50f))
    }
}
