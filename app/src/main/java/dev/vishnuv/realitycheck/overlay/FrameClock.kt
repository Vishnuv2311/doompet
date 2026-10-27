package dev.vishnuv.realitycheck.overlay

import android.view.Choreographer

// Drives animation only while something moves, at a rate the caller picks per frame. Each frame asks for
// the next one after a delay instead of waking on every vsync, so a 120 Hz screen doesn't cost more.
// onFrame returns false once everything has settled, and the clock stops scheduling entirely.
// frameDelayMs: wait before asking for the next frame; slow motion can run at a lower rate
class FrameClock(
    private val frameDelayMs: () -> Long = { FAST_FRAME_DELAY_MS },
    private val onFrame: (nowMs: Long) -> Boolean,
) : Choreographer.FrameCallback {
    private val choreographer = Choreographer.getInstance()
    var running = false
        private set

    fun start() {
        if (running) return
        running = true
        choreographer.postFrameCallback(this)
    }

    fun stop() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (onFrame(frameTimeNanos / 1_000_000)) choreographer.postFrameCallbackDelayed(this, frameDelayMs())
        else running = false
    }

    companion object {
        // Plus the wait for the next vsync: frames ~42 ms apart (about 24 fps), smooth enough for a throw
        const val FAST_FRAME_DELAY_MS = 34L
        // About 15 fps: short reactions (shake, puff) after a landing
        const val REACT_FRAME_DELAY_MS = 58L
        // About 12 fps: enough for slow, small moves
        const val SLOW_FRAME_DELAY_MS = 75L
    }
}
