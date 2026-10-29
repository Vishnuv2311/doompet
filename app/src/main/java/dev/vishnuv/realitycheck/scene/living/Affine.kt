package dev.vishnuv.realitycheck.scene.living

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// A 2D affine matrix that composes like the lab's DOMMatrix (each call applies before the ones already
// there), mutated in place so a frame allocates nothing. The view copies it into an android Matrix:
// setValues(a, c, e, b, d, f, 0, 0, 1).
class Affine {
    var a = 1f; private set
    var b = 0f; private set
    var c = 0f; private set
    var d = 1f; private set
    var e = 0f; private set
    var f = 0f; private set

    fun reset() { a = 1f; b = 0f; c = 0f; d = 1f; e = 0f; f = 0f }

    fun translate(tx: Float, ty: Float) {
        e += a * tx + c * ty
        f += b * tx + d * ty
    }

    fun rotate(degrees: Float) {
        if (degrees == 0f) return
        val r = degrees * PI.toFloat() / 180
        val cs = cos(r)
        val sn = sin(r)
        val na = a * cs + c * sn
        val nb = b * cs + d * sn
        c = -a * sn + c * cs
        d = -b * sn + d * cs
        a = na
        b = nb
    }

    fun scale(sx: Float, sy: Float) {
        a *= sx; b *= sx; c *= sy; d *= sy
    }

    fun mapX(x: Float, y: Float): Float = a * x + c * y + e
    fun mapY(x: Float, y: Float): Float = b * x + d * y + f
}
