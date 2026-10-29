package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Region

// Where the victim's art is solid, in fractions of its square: marks, stuck things and dropped hits must
// land on the body, not in the transparent air around it
interface BodyShape {
    // The art's visible extent
    val bounds: Region

    fun solid(x: Float, y: Float): Boolean

    // The first solid row of the column at x, or null when the column is empty
    fun topAt(x: Float): Float?

    // Every solid spot, for shapes whose middle is empty (a chair, a tyre, a pair of shoes)
    val solidPoints: List<Pt>
}

// The art's alpha on a small square grid (row-major, 0..255), like the lab's 64 px mask
class GridBody(private val size: Int, private val alpha: IntArray) : BodyShape {
    init {
        require(size > 0 && alpha.size == size * size) { "mask is ${alpha.size} cells, not $size×$size" }
    }

    override val bounds: Region = run {
        var l = size; var t = size; var r = -1; var b = -1
        for (i in alpha.indices) {
            if (alpha[i] <= VISIBLE) continue
            val x = i % size; val y = i / size
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        if (r < 0) Region(0f, 0f, 1f, 1f) else Region(l.toFloat() / size, t.toFloat() / size, (r + 1f) / size, (b + 1f) / size)
    }

    override fun solid(x: Float, y: Float): Boolean = alpha[cell(y) * size + cell(x)] > SOLID

    override fun topAt(x: Float): Float? {
        val c = cell(x)
        for (y in 0 until size) if (alpha[y * size + c] > SOLID) return y.toFloat() / size
        return null
    }

    override val solidPoints: List<Pt> by lazy {
        alpha.indices.filter { alpha[it] > SOLID }.map { Pt((it % size + 0.5f) / size, (it / size + 0.5f) / size) }
    }

    private fun cell(f: Float) = (f * size).toInt().coerceIn(0, size - 1)

    private companion object {
        const val VISIBLE = 90
        const val SOLID = 160
    }
}

// A picture this much wider than tall lies down (or is seen from the side): tipping it over would stand it on end
const val LYING_ASPECT = 1.18f

// Width over height as drawn at the end of the day, the day's swelling or sinking included
fun endAspect(body: BodyShape, perReel: PerReelSpec): Float {
    val a = perReel.amount
    val (sx, sy) = when (perReel.body) {
        BodyChange.SINK -> (1 + 0.08f * a) to (1 - 0.45f * a)
        BodyChange.INFLATE -> (1 + 0.7f * a) to (1 + 0.08f * a)
        else -> 1f to 1f
    }
    val b = body.bounds
    return (b.right - b.left) * sx / maxOf(0.01f, (b.bottom - b.top) * sy)
}
