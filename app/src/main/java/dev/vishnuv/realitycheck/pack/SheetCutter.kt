package dev.vishnuv.realitycheck.pack

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Pixels as Android's Bitmap.getPixels gives them, 0xAARRGGBB, row by row. Pure, so cutting is tested on the JVM.
class Argb(val w: Int, val h: Int, val px: IntArray = IntArray(w * h)) {
    init { require(w > 0 && h > 0 && px.size == w * h) }
    operator fun get(x: Int, y: Int) = px[y * w + x]
}

sealed interface CutProblem {
    // picture counts from 1. The background isn't one plain colour (a painted checkerboard, a scene behind the thing).
    data class NotPlain(val picture: Int) : CutProblem
    // A picture of 9 should be about square, 3 by 3
    data class NotSquare(val picture: Int) : CutProblem
    // cell is 1 to 9 on a picture of 9, null for a picture of its own
    data class Empty(val picture: Int, val cell: Int?) : CutProblem
}

sealed interface Cut {
    data class Ok(val frames: List<Argb>) : Cut
    data class Bad(val problem: CutProblem) : Cut
}

// Turns what the user's AI drew into frames: pictures of 9 cells (3 by 3), or one picture per frame. The flat
// background is taken out by its colour, read from the picture's edges. For plainScene, every frame but the thrown
// one is lined up by the bottom centre of what's drawn, at one shared size, so the thing doesn't jump between frames.
object SheetCutter {
    fun fromSheets(sheets: List<Argb>): Cut {
        val cells = mutableListOf<Piece>()
        sheets.forEachIndexed { i, sheet ->
            if (sheet.w.toFloat() / sheet.h !in 0.8f..1.25f) return Cut.Bad(CutProblem.NotSquare(i + 1))
            // Too small to hold 3 by 3 squares (a 1 px picture): there's no line to cut at, so nothing is drawn in it
            if (sheet.w < 3 || sheet.h < 3) return Cut.Bad(CutProblem.Empty(i + 1, 1))
            val keyed = keyOut(sheet) ?: return Cut.Bad(CutProblem.NotPlain(i + 1))
            val xs = splits(columnCounts(keyed, 0, 0, keyed.w, keyed.h))
            val ys = splits(rowCounts(keyed, 0, 0, keyed.w, keyed.h))
            for (r in 0 until 3) for (c in 0 until 3) {
                cells += piece(keyed, xs[c], ys[r], xs[c + 1], ys[r + 1]) ?: return Cut.Bad(CutProblem.Empty(i + 1, r * 3 + c + 1))
            }
        }
        return Cut.Ok(lineUp(cells))
    }

    fun fromPictures(pictures: List<Argb>): Cut {
        val pieces = pictures.mapIndexed { i, p ->
            val keyed = keyOut(p) ?: return Cut.Bad(CutProblem.NotPlain(i + 1))
            piece(keyed, 0, 0, keyed.w, keyed.h) ?: return Cut.Bad(CutProblem.Empty(i + 1, null))
        }
        return Cut.Ok(lineUp(pieces))
    }

    // Pictures for a plan the user's AI wrote itself: only the background goes, nothing moves
    fun backgroundsOnly(pictures: List<Argb>): Cut =
        Cut.Ok(pictures.mapIndexed { i, p -> keyOut(p) ?: return Cut.Bad(CutProblem.NotPlain(i + 1)) })

    // What's drawn in one cell: the keyed image and the drawing's bounds in it, right and bottom exclusive
    private class Piece(val img: Argb, val l: Int, val t: Int, val r: Int, val b: Int)

    private fun lineUp(pieces: List<Piece>): List<Argb> {
        val thrown = pieces.indices.filter { it % SET_PICTURES == Cell.THROWN.ordinal }.toSet()
        val bodies = pieces.filterIndexed { i, _ -> i !in thrown }.ifEmpty { pieces }
        // One square for every body frame, big enough for the widest and the tallest around the shared anchor
        val half = bodies.maxOf { p -> (p.r - p.l) / 2f }
        val up = bodies.maxOf { it.b - it.t }
        val side = ceil(maxOf(half * 2, up.toFloat()) * 1.08f).toInt() + 2
        val baseline = side - (side - up) / 2
        return pieces.mapIndexed { i, p ->
            if (i in thrown) alone(p) else place(p, side, side / 2f - (p.l + p.r) / 2f, (baseline - p.b).toFloat())
        }
    }

    // The thrown thing, centred in its own square
    private fun alone(p: Piece): Argb {
        val w = p.r - p.l
        val h = p.b - p.t
        val side = ceil(maxOf(w, h) * 1.1f).toInt() + 2
        return place(p, side, (side - w) / 2f - p.l, (side - h) / 2f - p.t)
    }

    private fun place(p: Piece, side: Int, dx: Float, dy: Float): Argb {
        val out = Argb(side, side)
        val ox = dx.roundToInt()
        val oy = dy.roundToInt()
        for (y in p.t until p.b) {
            val ty = y + oy
            if (ty !in 0 until side) continue
            for (x in p.l until p.r) {
                val tx = x + ox
                if (tx in 0 until side) out.px[ty * side + tx] = p.img[x, y]
            }
        }
        return out
    }

    // A few stray pixels don't count as a drawing
    private fun piece(img: Argb, x0: Int, y0: Int, x1: Int, y1: Int): Piece? {
        val min = maxOf(2, ((x1 - x0) * 0.004f).roundToInt())
        val cols = columnCounts(img, x0, y0, x1, y1)
        val rows = rowCounts(img, x0, y0, x1, y1)
        val l = cols.indexOfFirst { it >= min }
        val t = rows.indexOfFirst { it >= min }
        if (l < 0 || t < 0) return null
        return Piece(img, x0 + l, y0 + t, x0 + cols.indexOfLast { it >= min } + 1, y0 + rows.indexOfLast { it >= min } + 1)
    }

    // Where to cut into thirds: the emptiest line near each third, so a cell drawn a little off still comes out whole
    private fun splits(counts: IntArray): IntArray {
        val size = counts.size
        val reach = maxOf(1, (size * 0.08f).roundToInt())
        val cuts = (1..2).map { k ->
            val target = size * k / 3
            (maxOf(1, target - reach)..minOf(size - 1, target + reach)).minWith(compareBy<Int> { counts[it] }.thenBy { abs(it - target) })
        }
        return intArrayOf(0, cuts[0], cuts[1], size)
    }

    private fun columnCounts(img: Argb, x0: Int, y0: Int, x1: Int, y1: Int) = IntArray(x1 - x0).also { out ->
        for (y in y0 until y1) for (x in x0 until x1) if (img[x, y] ushr 24 >= SOLID) out[x - x0]++
    }

    private fun rowCounts(img: Argb, x0: Int, y0: Int, x1: Int, y1: Int) = IntArray(y1 - y0).also { out ->
        for (y in y0 until y1) for (x in x0 until x1) if (img[x, y] ushr 24 >= SOLID) out[y - y0]++
    }

    // The picture with its background see-through, or null if the background isn't one plain colour. A picture whose
    // edges are already see-through is used as it is.
    fun keyOut(img: Argb): Argb? {
        val edge = edgeSamples(img)
        if (edge.count { it ushr 24 < 128 } >= edge.size / 5) return img
        val key = median(edge)
        if (edge.count { distance(it, key) < PLAIN } < edge.size * 0.7f) return null
        val kr = key shr 16 and 0xFF
        val kg = key shr 8 and 0xFF
        val kb = key and 0xFF
        val greenKey = kg > kr + 60 && kg > kb + 60
        val out = IntArray(img.px.size)
        for (i in img.px.indices) {
            val c = img.px[i]
            val keep = ((distance(c, key) - LO) / (HI - LO)).coerceIn(0f, 1f)
            val a = ((c ushr 24) * keep).roundToInt()
            if (a == 0) continue
            var r = c shr 16 and 0xFF
            var g = c shr 8 and 0xFF
            var b = c and 0xFF
            if (keep < 1f) {
                // Take the background's share out of an edge pixel's colour
                r = ((r - (1 - keep) * kr) / keep).roundToInt().coerceIn(0, 255)
                g = ((g - (1 - keep) * kg) / keep).roundToInt().coerceIn(0, 255)
                b = ((b - (1 - keep) * kb) / keep).roundToInt().coerceIn(0, 255)
            }
            // Green light spills onto the thing's edges; the message asks for magenta when the thing may be green
            if (greenKey) g = minOf(g, maxOf(r, b) + SPILL)
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Argb(img.w, img.h, out)
    }

    private fun edgeSamples(img: Argb): IntArray {
        val step = maxOf(1, maxOf(img.w, img.h) / 200)
        val out = ArrayList<Int>()
        for (x in 0 until img.w step step) { out += img[x, 0]; out += img[x, img.h - 1] }
        for (y in 0 until img.h step step) { out += img[0, y]; out += img[img.w - 1, y] }
        return out.toIntArray()
    }

    private fun median(colours: IntArray): Int {
        fun mid(shift: Int) = colours.map { it shr shift and 0xFF }.sorted()[colours.size / 2]
        return (0xFF shl 24) or (mid(16) shl 16) or (mid(8) shl 8) or mid(0)
    }

    private fun distance(a: Int, b: Int): Float {
        val dr = (a shr 16 and 0xFF) - (b shr 16 and 0xFF)
        val dg = (a shr 8 and 0xFF) - (b shr 8 and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return sqrt((dr * dr + dg * dg + db * db).toFloat())
    }

    private const val SOLID = 64
    private const val PLAIN = 60f
    // Colour distance from the background at which a pixel starts to be kept, and is fully kept
    private const val LO = 45f
    private const val HI = 120f
    private const val SPILL = 12
}
