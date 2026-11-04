package dev.vishnuv.realitycheck.overlay

import dev.vishnuv.realitycheck.scene.Motion

// Animates on a scene's frame clock, so it shares the scene's frames instead of waking the phone for its own
interface ClockRider {
    val moving: Boolean

    // Draws this frame; true while it still moves
    fun step(now: Long): Boolean
}

// What the service and the builder's preview drive: a scene's overlay, whichever engine plays it. Main
// thread only.
interface ScenePlayer {
    // A reel app came to the front: show today's state
    fun show(count: Int, limit: Int)

    fun hide()

    // A reel was counted; motion tells how much the phone can afford right now
    // spaced: built-in and user scenes space out their volleys; the builder's Throw button plays every tap
    fun hit(count: Int, limit: Int, motion: Motion, spaced: Boolean = true)

    // Another scene was picked, or the service stops: remove every window and stop every clock
    fun release()

    // The user poked the victim: a few seconds of motion if it can move. Ignored during a volley.
    fun poke()

    // Shots in the air land now: a drag is about to move the widget
    fun landAll()

    // Puts the widget's top-left at (x, y) in the host's pixels. Moves windows and decodes nothing.
    fun moveTo(x: Int, y: Int)

    // How far right of the widget's left edge the scene draws, in widget widths
    val rightReach: Float

    // The victim now stands at this count: a throw landed (animated), or it changed with no throw
    var onCount: ((count: Int, limit: Int, animated: Boolean) -> Unit)?

    var rider: ClockRider?
}
