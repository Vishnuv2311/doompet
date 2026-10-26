package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class StuckArrowsTest {
    // Center in the middle; points right of, below and left of it
    private val body = StuckBody(centerX = 0.5f, centerY = 0.5f, points = floatArrayOf(0.7f, 0.5f, 0.5f, 0.8f, 0.3f, 0.5f))

    @Test fun `one arrow per reel, at the body's points in order`() {
        val arrows = stuckArrows(body, count = 2)
        assertEquals(listOf(0.7f to 0.5f, 0.5f to 0.8f), arrows.map { it.x to it.y })
    }

    @Test fun `arrows point into the body`() {
        val (right, below, left) = stuckArrows(body, count = 3)
        // Travel direction in degrees, y down: from the right edge heading left is 180
        assertEquals(180f, right.angle, 0.01f)
        assertEquals(-90f, below.angle, 0.01f)
        assertEquals(0f, left.angle, 0.01f)
    }

    @Test fun `no more arrows than the body has points or the cap allows`() {
        assertEquals(3, stuckArrows(body, count = 50).size)
        val many = StuckBody(0.5f, 0.5f, FloatArray(400) { 0.6f })
        assertEquals(MAX_STUCK_ARROWS, stuckArrows(many, count = 500).size)
    }
}
