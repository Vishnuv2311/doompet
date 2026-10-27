package dev.vishnuv.realitycheck.overlay

import android.graphics.Bitmap
import android.view.View
import dev.vishnuv.realitycheck.scene.LifePreset
import dev.vishnuv.realitycheck.scene.Moment

// What gets hit. SceneOverlay drives a target the same way whatever draws it: stage stills (user scenes)
// or a built-in pet's Lottie poses. At rest a target draws nothing new. Times are milliseconds on the
// Choreographer's clock (System.nanoTime).
interface Target {
    val view: View
    val life: LifePreset

    // 0 untouched .. 1 at the limit
    val health: Float

    // At the final stage nothing moves on its own any more
    val final: Boolean

    // The current stage has an extra frame to blink to
    val hasAlt: Boolean

    // The state for today's count. animate: react to a stage change (only while the frame clock runs)
    fun show(count: Int, limit: Int, animate: Boolean = false)

    // A shot is on its way (true) or has landed (false)
    fun incoming(on: Boolean, now: Long)

    // A shot just landed, after show() for its count
    fun impact(now: Long)

    fun startMoment(moment: Moment, now: Long)

    // Applies the motion for this frame; true while anything still moves
    fun step(now: Long): Boolean

    // Something fast is playing (a reaction, a cross-fade, a pop), as opposed to a slow life moment
    fun reacting(now: Long): Boolean

    // Where the hit that brings the count to `count` lands, in the view's pixels
    fun hitPoint(count: Int, limit: Int): Pair<Float, Float>

    fun release() {}
}

// What flies at a target. A stone tumbles; an arrow points where it flies.
class Projectile(val bitmap: Bitmap, val pointsAlongPath: Boolean, val bitmapAngle: Float = 0f)
