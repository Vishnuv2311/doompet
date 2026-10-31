package dev.vishnuv.realitycheck.overlay

import dev.vishnuv.realitycheck.scene.Motion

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
}
