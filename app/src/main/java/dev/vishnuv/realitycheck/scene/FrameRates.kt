package dev.vishnuv.realitycheck.scene

// How long the frame clock waits before asking for the next frame (plus the wait for the next vsync).
// Every frame costs CPU, so each kind of motion gets only the rate it needs.

// Frames ~42 ms apart (about 24 fps), smooth enough for a throw
const val FAST_FRAME_DELAY_MS = 34L

// About 15 fps: short reactions (shake, puff) after a landing
const val REACT_FRAME_DELAY_MS = 58L

// About 12 fps: enough for slow, small moves
const val SLOW_FRAME_DELAY_MS = 75L
