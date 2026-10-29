package dev.vishnuv.realitycheck.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameClockTest {
    // Records what the clock asks the scheduler for, instead of Choreographer
    private class FakeFrames : FrameClock.Frames {
        val posts = mutableListOf<Long>()
        var removed = 0
        override fun post(clock: FrameClock, delayMs: Long) { posts += delayMs }
        override fun remove(clock: FrameClock) { removed++ }
    }

    @Test fun `a hit during a slow idle frame draws at once instead of waiting for it`() {
        val frames = FakeFrames()
        val clock = FrameClock(frameDelayMs = { 240L }, onFrame = { true }, frames = frames)
        clock.start()
        clock.doFrame(0)
        assertEquals(listOf(0L, 240L), frames.posts)
        clock.startNow()
        assertEquals(1, frames.removed)
        assertEquals(listOf(0L, 240L, 0L), frames.posts)
    }

    @Test fun `startNow on a stopped clock starts it`() {
        val frames = FakeFrames()
        val clock = FrameClock(onFrame = { true }, frames = frames)
        clock.startNow()
        assertEquals(listOf(0L), frames.posts)
        assertEquals(true, clock.running)
    }
}
