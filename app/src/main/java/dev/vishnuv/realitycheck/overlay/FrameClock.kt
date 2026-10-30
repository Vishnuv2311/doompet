package dev.vishnuv.realitycheck.overlay

import android.view.Choreographer

// Drives animation only while something moves, at a rate the caller picks per frame. Each frame asks for
// the next one after a delay instead of waking on every vsync, so a 120 Hz screen doesn't cost more.
// onFrame returns false once everything has settled, and the clock stops scheduling entirely.
// frameDelayMs: wait before asking for the next frame; slow motion can run at a lower rate
class FrameClock(
    private val frameDelayMs: () -> Long = { FAST_FRAME_DELAY_MS },
    private val onFrame: (nowMs: Long) -> Boolean,
    private val frames: Frames = ChoreographerFrames,
) : Choreographer.FrameCallback {
    // Where frames come from: Choreographer on the device, a fake in tests
    interface Frames {
        fun post(clock: FrameClock, delayMs: Long)
        fun remove(clock: FrameClock)
    }

    private object ChoreographerFrames : Frames {
        override fun post(clock: FrameClock, delayMs: Long) =
            if (delayMs > 0) Choreographer.getInstance().postFrameCallbackDelayed(clock, delayMs) else Choreographer.getInstance().postFrameCallback(clock)

        override fun remove(clock: FrameClock) = Choreographer.getInstance().removeFrameCallback(clock)
    }

    var running = false
        private set

    fun start() {
        if (running) return
        running = true
        frames.post(this, 0)
    }

    // Something new must show now: a frame already waiting a slow idle delay is replaced by one at the next vsync
    fun startNow() {
        if (running) frames.remove(this)
        running = true
        frames.post(this, 0)
    }

    fun stop() {
        running = false
        frames.remove(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (onFrame(frameTimeNanos / 1_000_000)) frames.post(this, frameDelayMs())
        else running = false
    }

    // The rates live in scene/FrameRates.kt, where the pure-Kotlin scene logic can use them too
    companion object {
        const val FAST_FRAME_DELAY_MS = dev.vishnuv.realitycheck.scene.FAST_FRAME_DELAY_MS
        const val REACT_FRAME_DELAY_MS = dev.vishnuv.realitycheck.scene.REACT_FRAME_DELAY_MS
        const val SLOW_FRAME_DELAY_MS = dev.vishnuv.realitycheck.scene.SLOW_FRAME_DELAY_MS
    }
}
