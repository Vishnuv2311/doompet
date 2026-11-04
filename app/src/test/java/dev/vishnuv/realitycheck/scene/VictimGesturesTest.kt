package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VictimGesturesTest {
    private val log = mutableListOf<String>()
    private val g = VictimGestures(
        10f, 300, 400,
        object : VictimGestures.Listener {
            override fun poke() { log += "poke" }
            override fun resize() { log += "resize" }
            override fun open() { log += "open" }
            override fun dragStart() { log += "dragStart" }
            override fun dragBy(dx: Float, dy: Float) { log += "dragBy $dx $dy" }
            override fun drop() { log += "drop" }
        },
    )

    @Test fun `a tap pokes once the double-tap wait is over`() {
        g.down(0f, 0f, 0); g.up(10)
        assertEquals(emptyList<String>(), log); assertEquals(310L, g.nextDeadline)
        g.tick(310); assertEquals(listOf("poke"), log); assertNull(g.nextDeadline)
    }

    @Test fun `two quick taps resize and don't poke`() {
        g.down(0f, 0f, 0); g.up(10); g.down(0f, 0f, 100); g.up(150); g.tick(1000)
        assertEquals(listOf("resize"), log)
    }

    @Test fun `a held press opens, and moving after that does nothing`() {
        g.down(0f, 0f, 0); assertEquals(400L, g.nextDeadline); g.tick(400)
        g.move(100f, 100f); g.up(600); g.tick(2000)
        assertEquals(listOf("open"), log)
    }

    @Test fun `moving past the slop drags with the total offset`() {
        g.down(100f, 100f, 0); g.move(105f, 100f); assertEquals(emptyList<String>(), log)
        g.move(130f, 160f); assertEquals(listOf("dragStart", "dragBy 30.0 60.0"), log); assertNull(g.nextDeadline)
        g.move(140f, 170f); g.up(40); g.tick(2000)
        assertEquals(listOf("dragStart", "dragBy 30.0 60.0", "dragBy 40.0 70.0", "drop"), log)
    }

    @Test fun `a second press that moves is a drag, not a resize`() {
        g.down(0f, 0f, 0); g.up(10); g.down(0f, 0f, 100); g.move(50f, 0f); g.up(150); g.tick(2000)
        assertEquals(listOf("dragStart", "dragBy 50.0 0.0", "drop"), log)
    }

    @Test fun `a second press after the wait is two pokes`() {
        g.down(0f, 0f, 0); g.up(10); g.down(0f, 0f, 400); g.up(420); g.tick(720)
        assertEquals(listOf("poke", "poke"), log)
    }

    @Test fun `a cancel mid-drag drops once and later events do nothing`() {
        g.down(0f, 0f, 0); g.move(50f, 0f); g.cancel(); g.move(90f, 0f); g.up(30); g.tick(2000)
        assertEquals(listOf("dragStart", "dragBy 50.0 0.0", "drop"), log)
    }

    @Test fun `a cancel while pressed does nothing`() {
        g.down(0f, 0f, 0); g.cancel(); g.tick(2000); assertEquals(emptyList<String>(), log)
    }
}
