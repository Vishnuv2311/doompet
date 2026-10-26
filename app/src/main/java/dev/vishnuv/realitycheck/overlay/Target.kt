package dev.vishnuv.realitycheck.overlay

import android.graphics.Bitmap
import android.view.View

// What gets hit. SceneOverlay drives a target the same way whatever draws it: stage stills (user scenes)
// or a built-in pet's Lottie poses. At rest a target must draw nothing new.
interface Target {
    val view: View

    // Rocking angle in degrees while a hit lands; 0 at rest
    var recoil: Float

    // The settled state for today's count
    fun show(count: Int, limit: Int)

    // A shot is on its way (true) or has landed (false)
    fun incoming(on: Boolean) {}

    // Where the hit that brings the count to `count` lands, in the view's pixels
    fun hitPoint(count: Int, limit: Int): Pair<Float, Float>

    fun release() {}
}

// What flies at a target. A stone tumbles; an arrow points where it flies.
class Projectile(val bitmap: Bitmap, val pointsAlongPath: Boolean, val bitmapAngle: Float = 0f)
