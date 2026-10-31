package dev.vishnuv.realitycheck.scene.frames

import java.lang.management.ManagementFactory
import org.junit.Assert.assertTrue
import org.junit.Test

// A frame allocates nothing: FramePlayer.step runs up to 30 times a second for hours over the reel apps
class FramePlayerAllocationTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    // Bytes allocated by frames from..to (1 ms apart), after the same span once to warm up
    private fun FramePlayer.bytes(from: Long, to: Long): Long {
        for (t in from until to) { step(t); frameDelayMs(t) }
        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        for (t in to until to + (to - from)) { step(t); frameDelayMs(t) }
        return threads.getThreadAllocatedBytes(id) - before
    }

    private fun volley() = FramePlayer(testScene(testThrow().copy(after = After(dx = 0.3f, dy = 0.2f, ms = 300))), geo, seed = 3).also {
        it.start(0, 10, 0)
        it.hit(1, 10, 0, animate = true)
        it.hit(2, 10, 1, animate = true)
    }

    @Test fun `a frame of a volley allocates nothing`() {
        // A whole volley once first: the first run of each code path loads classes, which counts as allocation
        volley().bytes(0, 1600)
        val bytes = volley().bytes(300, 900)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }

    @Test fun `a frame of keep-moving idle allocates nothing`() {
        val p = FramePlayer(testScene(), geo, seed = 3)
        p.alwaysOn = true
        p.start(6, 10, 0)
        val bytes = p.bytes(0, 3000)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }

    @Test fun `a frame at the fewest allocates nothing`() {
        volley().also { it.fewest = true }.bytes(0, 1600)
        val p = volley()
        p.fewest = true
        val bytes = p.bytes(300, 900)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }
}
