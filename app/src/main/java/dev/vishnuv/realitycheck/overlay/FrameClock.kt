package dev.vishnuv.realitycheck.overlay

import android.view.Choreographer

// Drives animation only while something moves, at about 30 fps. Each frame asks for the next one after a
// delay instead of waking on every vsync, so a 120 Hz screen doesn't cost four times the wakeups.
// onFrame returns false once everything has settled, and the clock stops scheduling entirely.
class FrameClock(private val onFrame: (nowMs: Long) -> Boolean) : Choreographer.FrameCallback {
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
        if (onFrame(frameTimeNanos / 1_000_000)) choreographer.postFrameCallbackDelayed(this, NEXT_FRAME_DELAY_MS)
        else running = false
    }

    private companion object {
        // Plus the wait for the next vsync, this lands frames ~33 ms apart
        const val NEXT_FRAME_DELAY_MS = 25L
    }
}
