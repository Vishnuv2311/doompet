package dev.vishnuv.realitycheck.blockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignMathTest {
    @Test fun fitCanvasSameAspectFills() {
        val box = fitCanvas(1080f, 2400f, 0.45f)
        assertEquals(0f, box.left, 0.01f)
        assertEquals(0f, box.top, 0.01f)
        assertEquals(1080f, box.width, 0.01f)
        assertEquals(2400f, box.height, 0.01f)
    }

    @Test fun fitCanvasLandscapeCentres() {
        val box = fitCanvas(2400f, 1080f, 0.45f)
        assertEquals(1080f, box.height, 0.01f)
        assertEquals(486f, box.width, 0.01f)
        assertEquals(957f, box.left, 0.01f)
        assertEquals(0f, box.top, 0.01f)
    }

    @Test fun fitCanvasWiderCanvasCentresVertically() {
        val box = fitCanvas(1000f, 2000f, 1f)
        assertEquals(1000f, box.width, 0.01f)
        assertEquals(1000f, box.height, 0.01f)
        assertEquals(500f, box.top, 0.01f)
    }

    @Test fun fitCanvasBadAspectFills() {
        for (bad in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(Box(0f, 0f, 1080f, 2400f), fitCanvas(1080f, 2400f, bad))
        }
    }

    @Test fun snapCatchesNearCentre() {
        assertEquals(0.5f, snap(0.51f)!!, 0f)
        assertNull(snap(0.52f))
    }

    @Test fun overBinInsideRadius() {
        assertTrue(overBin(100f, 100f, 100f, 100f, 50f))
        assertTrue(overBin(130f, 140f, 100f, 100f, 50f))
        assertFalse(overBin(140f, 140f, 100f, 100f, 50f))
    }

    @Test fun undoCapsAtFifty() {
        val stack = UndoStack<Int>()
        assertFalse(stack.canUndo)
        repeat(60) { stack.push(it) }
        assertTrue(stack.canUndo)
        val popped = (1..50).map { stack.pop() }
        popped.forEach { assertNotNull(it) }
        assertEquals(59, popped.first())
        assertEquals(10, popped.last())
        assertNull(stack.pop())
        assertFalse(stack.canUndo)
    }

    private fun layerAt(id: String, cx: Float, cy: Float) =
        TextLayer(id, id, 0, DesignFont.BOLD, Pill.NONE, Align.CENTER, cx, cy, 1f, 0f)

    @Test
    fun readingOrderTopToBottom() {
        // Drawn bottom, top, right-middle, left-middle, and a tie with "top" further right
        val layers = listOf(
            layerAt("bottom", 0.5f, 0.8f), layerAt("top", 0.5f, 0.1f),
            layerAt("midRight", 0.7f, 0.4f), layerAt("midLeft", 0.3f, 0.4f), layerAt("topRight", 0.9f, 0.1f),
        )
        assertEquals(listOf("top", "topRight", "midLeft", "midRight", "bottom"), readingOrder(layers))
        assertEquals(emptyList<String>(), readingOrder(emptyList()))
    }
}
